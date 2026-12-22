package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Reimplements the transtator rule {@code DoubleCheckedLockingFix}.
 * <p>
 * Double-checked locking reads the field once outside the lock. Without {@code volatile}, the Java memory model lets another
 * thread see the field set before the object it points to is fully constructed, so that thread uses a half-built object.
 * Declaring the field {@code volatile} makes the idiom correct, keeps its lock-free fast path and leaves the locking as written.
 */
public class DoubleCheckedLockingFieldsMustBeVolatile extends Recipe {

    @Override
    public String getDisplayName() {
        return "Fields lazily initialized with double-checked locking must be `volatile`";
    }

    @Override
    public String getDescription() {
        return "Double-checked locking (`if (field == null) { synchronized (lock) { if (field == null) { field = ...; } } }`) " +
               "is broken unless the field is `volatile`: another thread can see the field set before the object is fully constructed. " +
               "Adds `volatile` to fields of the same class initialized this way. Reimplements the transtator rule `DoubleCheckedLockingFix`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("concurrency");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                Set<String> lazyFields = doubleCheckedFields(cd);
                if (lazyFields.isEmpty()) {
                    return cd;
                }
                return cd.withBody(cd.getBody().withStatements(ListUtils.map(cd.getBody().getStatements(), statement -> {
                    if (statement instanceof J.VariableDeclarations field && needsVolatile(field, lazyFields)) {
                        return FieldModifiers.add(field, J.Modifier.Type.Volatile);
                    }
                    return statement;
                })));
            }
        };
    }

    private static boolean needsVolatile(J.VariableDeclarations field, Set<String> lazyFields) {
        if (field.hasModifier(J.Modifier.Type.Volatile) || field.hasModifier(J.Modifier.Type.Final)) {
            return false;
        }
        for (J.VariableDeclarations.NamedVariable variable : field.getVariables()) {
            if (lazyFields.contains(variable.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    /*
     * Names of the fields of this class that are checked for null both outside and inside a synchronized block.
     */
    private static Set<String> doubleCheckedFields(J.ClassDeclaration classDecl) {
        JavaType.FullyQualified classType = classDecl.getType();
        Set<String> fields = new HashSet<>();
        new JavaIsoVisitor<Set<String>>() {
            @Override
            public J.If visitIf(J.If iff, Set<String> found) {
                JavaType.Variable outer = nullCheckedField(iff.getIfCondition().getTree());
                if (outer != null && iff.getElsePart() == null && TypeUtils.isOfType(outer.getOwner(), classType) &&
                    onlyStatement(iff.getThenPart()) instanceof J.Synchronized sync) {
                    for (Statement statement : sync.getBody().getStatements()) {
                        if (statement instanceof J.If inner && sameField(outer, nullCheckedField(inner.getIfCondition().getTree()))) {
                            found.add(outer.getName());
                        }
                    }
                }
                return super.visitIf(iff, found);
            }

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration nested, Set<String> found) {
                // A nested class is handled when the recipe visits it, against its own fields
                return nested == classDecl ? super.visitClassDeclaration(nested, found) : nested;
            }
        }.visit(classDecl, fields);
        return fields;
    }

    private static boolean sameField(JavaType.Variable outer, JavaType.@Nullable Variable inner) {
        return inner != null && outer.getName().equals(inner.getName()) && TypeUtils.isOfType(outer.getOwner(), inner.getOwner());
    }

    private static Statement onlyStatement(Statement statement) {
        if (statement instanceof J.Block block && block.getStatements().size() == 1) {
            return block.getStatements().get(0);
        }
        return statement;
    }

    /*
     * The field compared with null in "field == null", "null == field" or "this.field == null", if that is what the condition is.
     */
    private static JavaType.@Nullable Variable nullCheckedField(Expression condition) {
        if (condition instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
            return nullCheckedField(inside);
        }
        if (!(condition instanceof J.Binary binary) || binary.getOperator() != J.Binary.Type.Equal) {
            return null;
        }
        if (isNull(binary.getRight())) {
            return FieldModifiers.fieldOf(binary.getLeft());
        }
        if (isNull(binary.getLeft())) {
            return FieldModifiers.fieldOf(binary.getRight());
        }
        return null;
    }

    private static boolean isNull(Expression expression) {
        return expression instanceof J.Literal literal && literal.getValue() == null && literal.getType() == JavaType.Primitive.Null;
    }
}
