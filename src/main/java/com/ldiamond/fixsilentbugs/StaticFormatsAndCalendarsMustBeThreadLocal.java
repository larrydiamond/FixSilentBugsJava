package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reimplements the transtator rule {@code NotThreadSafeNotStatic}.
 * <p>
 * {@code SimpleDateFormat}, {@code DecimalFormat}, {@code MessageFormat} and every other {@code java.text.Format}, and
 * {@code Calendar}, keep their working state in fields. A static one is shared by every thread, so concurrent calls corrupt
 * each other and return wrong dates and numbers without any exception. Transtator removed {@code static}, which still shares
 * the object when the instance is a singleton such as a Spring bean; this recipe gives each thread its own copy instead.
 */
public class StaticFormatsAndCalendarsMustBeThreadLocal extends Recipe {

    private static final String FORMAT = "java.text.Format";
    private static final String CALENDAR = "java.util.Calendar";

    @Override
    public String getDisplayName() {
        return "Static `Format` and `Calendar` fields must be `ThreadLocal`";
    }

    @Override
    public String getDescription() {
        return "`SimpleDateFormat`, `DecimalFormat` and the other `java.text.Format` classes, and `Calendar`, are not thread-safe: " +
               "a static one shared between threads silently returns wrong results. Wraps a private static field of these types in " +
               "`ThreadLocal.withInitial(..)` and reads it with `.get()`, so each thread gets its own copy. Fields that are reassigned, " +
               "annotated, or already guarded with `synchronized (field)` are left alone. Reimplements the transtator rule `NotThreadSafeNotStatic`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("concurrency");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesType<>(FORMAT, true), new UsesType<>(CALENDAR, true)), new JavaVisitor<>() {
            @Override
            public J visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                Map<String, JavaType.FullyQualified> fields = candidateFields(cu);
                if (fields.isEmpty()) {
                    return cu;
                }
                return new ToThreadLocal(fields).visitNonNull(cu, ctx, getCursor().getParentOrThrow());
            }
        });
    }

    /*
     * The private static Format and Calendar fields of the file that are safe to convert, by field key, with their declared type.
     */
    private static Map<String, JavaType.FullyQualified> candidateFields(JavaSourceFile sourceFile) {
        Map<String, JavaType.FullyQualified> fields = new HashMap<>();
        new JavaIsoVisitor<Map<String, JavaType.FullyQualified>>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations field, Map<String, JavaType.FullyQualified> found) {
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(field.getType());
                if (isConvertible(field, type, getCursor())) {
                    found.put(FieldModifiers.key(field.getVariables().get(0).getVariableType()), type);
                }
                return super.visitVariableDeclarations(field, found);
            }
        }.visit(sourceFile, fields);

        // A field that is written after its initializer, or that the code already locks on, stays as it is
        new JavaIsoVisitor<Map<String, JavaType.FullyQualified>>() {
            @Override
            public J.Assignment visitAssignment(J.Assignment assignment, Map<String, JavaType.FullyQualified> found) {
                found.remove(FieldModifiers.key(FieldModifiers.fieldOf(assignment.getVariable())));
                return super.visitAssignment(assignment, found);
            }

            @Override
            public J.Synchronized visitSynchronized(J.Synchronized sync, Map<String, JavaType.FullyQualified> found) {
                found.remove(FieldModifiers.key(FieldModifiers.fieldOf(sync.getLock().getTree())));
                return super.visitSynchronized(sync, found);
            }
        }.visit(sourceFile, fields);
        return fields;
    }

    private static boolean isConvertible(J.VariableDeclarations field, JavaType.FullyQualified type, Cursor cursor) {
        return type != null &&
               (TypeUtils.isAssignableTo(FORMAT, type) || TypeUtils.isAssignableTo(CALENDAR, type)) &&
               cursor.getParentTreeCursor().getValue() instanceof J.Block block &&
               cursor.getParentTreeCursor().getParentTreeCursor().getValue() instanceof J.ClassDeclaration &&
               block.getStatements().contains(field) &&
               field.hasModifier(J.Modifier.Type.Private) &&
               field.hasModifier(J.Modifier.Type.Static) &&
               !FieldModifiers.hasAnnotations(field) &&
               field.getVariables().size() == 1 &&
               field.getVariables().get(0).getInitializer() != null &&
               FieldModifiers.key(field.getVariables().get(0).getVariableType()) != null;
    }

    private static final class ToThreadLocal extends JavaVisitor<ExecutionContext> {
        private final Map<String, JavaType.FullyQualified> fields;

        ToThreadLocal(Map<String, JavaType.FullyQualified> fields) {
            this.fields = fields;
        }

        @Override
        public J visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
            J.VariableDeclarations field = (J.VariableDeclarations) super.visitVariableDeclarations(multiVariable, ctx);
            J.VariableDeclarations.NamedVariable variable = field.getVariables().get(0);
            JavaType.FullyQualified type = fields.get(FieldModifiers.key(variable.getVariableType()));
            Expression initializer = variable.getInitializer();
            if (type == null || initializer == null || field.getTypeExpression() == null) {
                return field;
            }
            String modifiers = field.getModifiers().stream().map(modifier -> modifier.getType().name().toLowerCase()).collect(Collectors.joining(" "));
            String typeText = field.getTypeExpression().print(getCursor()).trim();
            return JavaTemplate.builder(modifiers + " ThreadLocal<" + typeText + "> " + variable.getSimpleName() +
                                        " = ThreadLocal.withInitial(() -> #{any(" + type.getFullyQualifiedName() + ")});")
                    .contextSensitive()
                    .imports(type.getFullyQualifiedName())
                    .build()
                    .apply(getCursor(), field.getCoordinates().replace(), initializer);
        }

        @Override
        public J visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
            Object parent = getCursor().getParentTreeCursor().getValue();
            if (parent instanceof J.VariableDeclarations.NamedVariable ||
                parent instanceof J.FieldAccess fieldAccess && fieldAccess.getName() == identifier) {
                return identifier;
            }
            return readThroughGet(identifier, FieldModifiers.fieldOf(identifier));
        }

        @Override
        public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
            J.FieldAccess fa = (J.FieldAccess) super.visitFieldAccess(fieldAccess, ctx);
            return readThroughGet(fa, FieldModifiers.fieldOf(fa));
        }

        /*
         * Every read of a converted field becomes field.get(), the copy that belongs to the current thread.
         */
        private J readThroughGet(Expression read, JavaType.@Nullable Variable variable) {
            JavaType.FullyQualified type = fields.get(FieldModifiers.key(variable));
            if (type == null) {
                return read;
            }
            return JavaTemplate.builder("#{any(java.lang.ThreadLocal<" + type.getFullyQualifiedName() + ">)}.get()")
                    .build()
                    .apply(getCursor(), read.getCoordinates().replace(), read);
        }
    }
}
