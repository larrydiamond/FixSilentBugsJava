package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Reimplements the first half of the transtator rule {@code PrivateFinalStaticToo}.
 * <p>
 * A {@code final} instance field initialized with a constant holds the same value in every instance, so each object carries
 * a copy it does not need. Making it {@code static} keeps one copy and makes it a compile-time constant. Every existing use,
 * including {@code this.FIELD} and {@code other.FIELD}, still compiles.
 */
public class FinalFieldsWithConstantValuesShouldBeStatic extends Recipe {

    @Override
    public String getDisplayName() {
        return "`final` fields with constant values should be `static`";
    }

    @Override
    public String getDescription() {
        return "Adds `static` to `final` instance fields of a primitive or `String` type whose initializer is a constant expression, " +
               "such as `private final int MAX_RETRIES = 3;`, since every instance holds the same value. Fields with annotations, " +
               "and fields of `Serializable` classes, whose serialized form would change, are left alone. " +
               "Reimplements the transtator rule `PrivateFinalStaticToo`.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                J.VariableDeclarations field = super.visitVariableDeclarations(multiVariable, ctx);
                if (field.hasModifier(J.Modifier.Type.Final) && !field.hasModifier(J.Modifier.Type.Static) &&
                    !FieldModifiers.hasAnnotations(field) && isPrimitiveOrString(field.getType()) &&
                    allInitializedWithConstants(field) && isFieldOfNonSerializableClass(getCursor())) {
                    return FieldModifiers.add(field, J.Modifier.Type.Static);
                }
                return field;
            }
        };
    }

    private static boolean isPrimitiveOrString(@Nullable JavaType type) {
        return type instanceof JavaType.Primitive primitive && primitive != JavaType.Primitive.None && primitive != JavaType.Primitive.Null ||
               TypeUtils.isString(type);
    }

    private static boolean allInitializedWithConstants(J.VariableDeclarations field) {
        for (J.VariableDeclarations.NamedVariable variable : field.getVariables()) {
            if (!isConstant(variable.getInitializer())) {
                return false;
            }
        }
        return true;
    }

    /*
     * Literals, and operators applied to them: a subset of the Java Language Specification's constant expressions that is
     * enough for the common cases and never wrong.
     */
    private static boolean isConstant(@Nullable Expression expression) {
        if (expression instanceof J.Literal literal) {
            return literal.getValue() != null;
        }
        if (expression instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
            return isConstant(inside);
        }
        if (expression instanceof J.Unary unary) {
            return unary.getOperator() == J.Unary.Type.Negative || unary.getOperator() == J.Unary.Type.Positive ||
                   unary.getOperator() == J.Unary.Type.Complement || unary.getOperator() == J.Unary.Type.Not
                    ? isConstant(unary.getExpression()) : false;
        }
        if (expression instanceof J.Binary binary) {
            return isConstant(binary.getLeft()) && isConstant(binary.getRight());
        }
        return false;
    }

    /*
     * A field declared directly in the body of a class or enum: not a local variable, not an interface or record member,
     * and not in a class whose serialized form includes its instance fields.
     */
    private static boolean isFieldOfNonSerializableClass(Cursor cursor) {
        Cursor parent = cursor.getParentTreeCursor();
        if (!(parent.getValue() instanceof J.Block) || !(parent.getParentTreeCursor().getValue() instanceof J.ClassDeclaration classDecl)) {
            return false;
        }
        J.ClassDeclaration.Kind.Type kind = classDecl.getKind();
        return (kind == J.ClassDeclaration.Kind.Type.Class || kind == J.ClassDeclaration.Kind.Type.Enum) &&
               classDecl.getType() != null && !TypeUtils.isAssignableTo("java.io.Serializable", classDecl.getType());
    }
}
