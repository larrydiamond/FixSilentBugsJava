package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * {@code volatile} makes each read and write of a field visible to other threads, but {@code count++} is a read followed
 * by a write. Two threads can read the same value and both write it back plus one, so increments are lost under load
 * without any error. {@code AtomicInteger} and {@code AtomicLong} do the read and the write as one step.
 */
public class VolatileCompoundOperationsShouldUseAtomics extends Recipe {

    private static final String ATOMIC_INTEGER = "java.util.concurrent.atomic.AtomicInteger";
    private static final String ATOMIC_LONG = "java.util.concurrent.atomic.AtomicLong";

    @Override
    public String getDisplayName() {
        return "`volatile` fields updated with compound operators should be atomics";
    }

    @Override
    public String getDescription() {
        return "Turns a private `volatile int` or `volatile long` field that is updated with `++`, `--`, `+=` or `-=` into a " +
               "`final AtomicInteger` or `AtomicLong`, and rewrites every use: `count++` becomes `count.getAndIncrement()`, " +
               "`count += n` becomes `count.addAndGet(n)`, `count = n` becomes `count.set(n)` and a read becomes `count.get()`. " +
               "Fields used in any other way, such as with `*=`, are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3078");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                Map<JavaType.Variable, String> fields = candidateFields(cd);
                if (fields.isEmpty()) {
                    return cd;
                }
                for (Map.Entry<JavaType.Variable, String> field : fields.entrySet()) {
                    maybeAddImport(field.getValue());
                }
                return (J.ClassDeclaration) new UseAtomics(fields).visitNonNull(cd, ctx, getCursor().getParentOrThrow());
            }
        };
    }

    /*
     * Private, volatile, non-final int and long fields declared alone, that are updated with ++, -- or a compound
     * assignment at least once, and used nowhere in a way this recipe cannot rewrite. Mapped to the atomic type to use.
     */
    private static Map<JavaType.Variable, String> candidateFields(J.ClassDeclaration classDecl) {
        Map<JavaType.Variable, String> candidates = declaredCandidates(classDecl);
        if (candidates.isEmpty()) {
            return candidates;
        }
        FieldUses uses = new FieldUses(candidates.keySet());
        uses.visit(classDecl, 0);
        candidates.keySet().removeIf(field -> !uses.updated.contains(field) || uses.unsupported.contains(field));
        return candidates;
    }

    /*
     * The private, volatile, non-final, unannotated int and long fields declared alone, mapped to the atomic type to use.
     */
    private static Map<JavaType.Variable, String> declaredCandidates(J.ClassDeclaration classDecl) {
        Map<JavaType.Variable, String> candidates = new HashMap<>();
        for (Statement statement : classDecl.getBody().getStatements()) {
            if (statement instanceof J.VariableDeclarations field && isCandidateDeclaration(field)) {
                String atomic = atomicTypeFor(field.getType());
                if (atomic != null) {
                    candidates.put(field.getVariables().get(0).getVariableType(), atomic);
                }
            }
        }
        return candidates;
    }

    private static boolean isCandidateDeclaration(J.VariableDeclarations field) {
        return field.getVariables().size() == 1 &&
               field.hasModifier(J.Modifier.Type.Private) && field.hasModifier(J.Modifier.Type.Volatile) &&
               !field.hasModifier(J.Modifier.Type.Final) && !FieldModifiers.hasAnnotations(field) &&
               field.getVariables().get(0).getVariableType() != null;
    }

    private static @Nullable String atomicTypeFor(@Nullable JavaType type) {
        if (type == JavaType.Primitive.Int) {
            return ATOMIC_INTEGER;
        }
        return type == JavaType.Primitive.Long ? ATOMIC_LONG : null;
    }

    /*
     * Records which candidate fields are updated with ++, -- or a compound assignment, and which are used in a way this
     * recipe cannot rewrite.
     */
    private static class FieldUses extends JavaIsoVisitor<Integer> {
        private final Set<JavaType.Variable> candidates;
        final Set<JavaType.Variable> updated = new HashSet<>();
        final Set<JavaType.Variable> unsupported = new HashSet<>();

        FieldUses(Set<JavaType.Variable> candidates) {
            this.candidates = candidates;
        }

        @Override
        public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
            JavaType.Variable field = identifier.getFieldType();
            if (field != null && candidates.contains(field) && !isDeclaration(getCursor())) {
                recordUse(field, isNameOfFieldAccess(getCursor()) ? getCursor().getParentTreeCursor() : getCursor());
            }
            return identifier;
        }

        private void recordUse(JavaType.Variable field, Cursor use) {
            Object parent = use.getParentTreeCursor().getValue();
            Expression expression = use.getValue();
            if (parent instanceof J.Unary unary && unary.getExpression() == expression) {
                updated.add(field);
            } else if (parent instanceof J.AssignmentOperation operation && operation.getVariable() == expression) {
                if (operation.getOperator() == J.AssignmentOperation.Type.Addition ||
                    operation.getOperator() == J.AssignmentOperation.Type.Subtraction) {
                    updated.add(field);
                } else {
                    unsupported.add(field);
                }
            } else if (parent instanceof J.Assignment assignment && assignment.getVariable() == expression &&
                       !(use.getParentTreeCursor().getParentTreeCursor().getValue() instanceof J.Block)) {
                unsupported.add(field);
            }
        }
    }

    private static boolean isDeclaration(Cursor identifierCursor) {
        return identifierCursor.getParentTreeCursor().getValue() instanceof J.VariableDeclarations.NamedVariable variable &&
               variable.getName() == identifierCursor.getValue();
    }

    private static boolean isNameOfFieldAccess(Cursor identifierCursor) {
        return identifierCursor.getParentTreeCursor().getValue() instanceof J.FieldAccess fieldAccess &&
               fieldAccess.getName() == identifierCursor.getValue();
    }

    private static class UseAtomics extends JavaVisitor<ExecutionContext> {
        private final Map<JavaType.Variable, String> fields;

        UseAtomics(Map<JavaType.Variable, String> fields) {
            this.fields = fields;
        }

        @Override
        public J visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
            J.VariableDeclarations field = (J.VariableDeclarations) super.visitVariableDeclarations(multiVariable, ctx);
            JavaType.Variable variable = field.getVariables().get(0).getVariableType();
            String atomic = variable == null ? null : fields.get(variable);
            if (atomic == null || field.getVariables().size() != 1) {
                return field;
            }
            String simpleName = atomic.substring(atomic.lastIndexOf('.') + 1);
            Expression initializer = field.getVariables().get(0).getInitializer();
            String code = (initializer == null ? "new " + simpleName + "()" : "new " + simpleName + "(#{any()})");
            J.VariableDeclarations declaration = JavaTemplate.builder(modifiersText(field) + simpleName + " " +
                                                                     field.getVariables().get(0).getSimpleName() + " = " + code + ";")
                    .imports(atomic)
                    .contextSensitive()
                    .build()
                    .apply(getCursor(), field.getCoordinates().replace(),
                            initializer == null ? new Object[0] : new Object[]{initializer});
            return declaration.withPrefix(field.getPrefix());
        }

        @Override
        public J visitUnary(J.Unary unary, ExecutionContext ctx) {
            Expression operand = unary.getExpression();
            if (!isField(operand)) {
                return super.visitUnary(unary, ctx);
            }
            String method;
            switch (unary.getOperator()) {
                case PreIncrement:
                    method = "incrementAndGet";
                    break;
                case PostIncrement:
                    method = "getAndIncrement";
                    break;
                case PreDecrement:
                    method = "decrementAndGet";
                    break;
                case PostDecrement:
                    method = "getAndDecrement";
                    break;
                default:
                    return super.visitUnary(unary, ctx);
            }
            return call(operand, method, null, unary);
        }

        @Override
        public J visitAssignmentOperation(J.AssignmentOperation operation, ExecutionContext ctx) {
            if (!isField(operation.getVariable())) {
                return super.visitAssignmentOperation(operation, ctx);
            }
            Expression amount = (Expression) visitNonNull(operation.getAssignment(), ctx, getCursor());
            boolean subtract = operation.getOperator() == J.AssignmentOperation.Type.Subtraction;
            return call(operation.getVariable(), "addAndGet", subtract ? "-(#{any()})" : "#{any()}", operation, amount);
        }

        @Override
        public J visitAssignment(J.Assignment assignment, ExecutionContext ctx) {
            if (!isField(assignment.getVariable())) {
                return super.visitAssignment(assignment, ctx);
            }
            Expression value = (Expression) visitNonNull(assignment.getAssignment(), ctx, getCursor());
            return call(assignment.getVariable(), "set", "#{any()}", assignment, value);
        }

        @Override
        public J visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
            if (!isField(identifier) || isDeclaration(getCursor()) || isNameOfFieldAccess(getCursor())) {
                return identifier;
            }
            return call(identifier, "get", null, identifier);
        }

        @Override
        public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
            if (!isField(fieldAccess)) {
                return super.visitFieldAccess(fieldAccess, ctx);
            }
            return call(fieldAccess, "get", null, fieldAccess);
        }

        private boolean isField(Expression expression) {
            JavaType.Variable field = FieldModifiers.fieldOf(expression);
            return field != null && fields.containsKey(field);
        }

        /*
         * Replaces "replaced" with "reference.method(argument)", the reference typed as the atomic it now is.
         */
        private J call(Expression reference, String method, @Nullable String argumentCode, Expression replaced, Object... arguments) {
            JavaType.Variable field = FieldModifiers.fieldOf(reference);
            String atomic = fields.get(field);
            JavaType.FullyQualified atomicType = JavaType.ShallowClass.build(atomic);
            Expression typed = retype(reference, field.withType(atomicType), atomicType);
            Object[] all = new Object[arguments.length + 1];
            all[0] = typed;
            System.arraycopy(arguments, 0, all, 1, arguments.length);
            return JavaTemplate.builder("#{any(" + atomic + ")}." + method + "(" + (argumentCode == null ? "" : argumentCode) + ")")
                    .build()
                    .apply(getCursor(), replaced.getCoordinates().replace(), all);
        }

        private static Expression retype(Expression reference, JavaType.Variable field, JavaType type) {
            if (reference instanceof J.FieldAccess fieldAccess) {
                return fieldAccess.withName(fieldAccess.getName().withType(type).withFieldType(field)).withType(type);
            }
            return ((J.Identifier) reference).withType(type).withFieldType(field);
        }

        private static String modifiersText(J.VariableDeclarations field) {
            StringBuilder text = new StringBuilder();
            for (J.Modifier modifier : field.getModifiers()) {
                if (modifier.getType() != J.Modifier.Type.Volatile) {
                    text.append(modifier.getType().name().toLowerCase()).append(' ');
                }
            }
            return text.append("final ").toString();
        }
    }
}
