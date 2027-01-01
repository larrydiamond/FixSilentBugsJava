package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Set;

/**
 * NaN is not equal to anything, itself included, so {@code x == Double.NaN} is always {@code false} and
 * {@code x != Double.NaN} is always {@code true}. The check compiles, reads naturally, and never finds the NaN it was
 * written for.
 */
public class NaNShouldBeCheckedWithIsNaN extends Recipe {

    @Override
    public String getDisplayName() {
        return "NaN should be checked with `isNaN`, not with `==` or `!=`";
    }

    @Override
    public String getDescription() {
        return "Replaces `x == Double.NaN` with `Double.isNaN(x)` and `x != Double.NaN` with `!Double.isNaN(x)`, and the same " +
               "for `Float.NaN`, because NaN is never equal to anything, so the comparisons are always `false` and `true`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9147");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitBinary(J.Binary binary, ExecutionContext ctx) {
                J.Binary b = (J.Binary) super.visitBinary(binary, ctx);
                if (b.getOperator() != J.Binary.Type.Equal && b.getOperator() != J.Binary.Type.NotEqual) {
                    return b;
                }
                Expression value;
                if (isNaN(b.getRight()) && !isNaN(b.getLeft())) {
                    value = b.getLeft();
                } else if (isNaN(b.getLeft()) && !isNaN(b.getRight())) {
                    value = b.getRight();
                } else {
                    return b;
                }
                boolean isFloat = TypeUtils.isOfType(value.getType(), JavaType.Primitive.Float) ||
                                  TypeUtils.isOfClassType(value.getType(), "java.lang.Float");
                String wrapper = isFloat ? "Float" : "Double";
                String check = wrapper + ".isNaN(#{any(" + (isFloat ? "float" : "double") + ")})";
                return JavaTemplate.builder(b.getOperator() == J.Binary.Type.Equal ? check : "!" + check)
                        .build()
                        .apply(getCursor(), b.getCoordinates().replace(), value);
            }
        };
    }

    private static boolean isNaN(Expression expression) {
        JavaType.Variable field = null;
        Expression e = Expressions.unwrap(expression);
        if (e instanceof J.FieldAccess access) {
            field = access.getName().getFieldType();
        } else if (e instanceof J.Identifier identifier) {
            field = identifier.getFieldType();
        }
        return field != null && "NaN".equals(field.getName()) &&
               (TypeUtils.isOfClassType(field.getOwner(), "java.lang.Double") ||
                TypeUtils.isOfClassType(field.getOwner(), "java.lang.Float"));
    }
}
