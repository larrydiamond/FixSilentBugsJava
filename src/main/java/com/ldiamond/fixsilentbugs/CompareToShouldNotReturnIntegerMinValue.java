package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JLeftPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.Set;

import static org.openrewrite.Tree.randomId;

/**
 * Callers often reverse an order by negating a comparison, but {@code -Integer.MIN_VALUE} is still
 * {@code Integer.MIN_VALUE}, so a {@code compareTo} or {@code compare} that returns it silently sorts the wrong way when
 * reversed. Any negative number means "less than", so -1 does the same job and survives negation.
 */
public class CompareToShouldNotReturnIntegerMinValue extends Recipe {

    @Override
    public String getDisplayName() {
        return "`compareTo` should not return `Integer.MIN_VALUE`";
    }

    @Override
    public String getDescription() {
        return "Replaces `return Integer.MIN_VALUE;` with `return -1;` in `compareTo(T)` and `compare(T, T)` methods that return " +
               "`int`, because negating `Integer.MIN_VALUE` to reverse the order gives `Integer.MIN_VALUE` again.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2167");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Return visitReturn(J.Return aReturn, ExecutionContext ctx) {
                J.Return r = super.visitReturn(aReturn, ctx);
                Expression value = r.getExpression();
                if (value == null || !isIntegerMinValue(value)) {
                    return r;
                }
                J.MethodDeclaration method = Enclosing.method(getCursor());
                if (method == null || !(Enclosing.isMethod(method, "compareTo", JavaType.Primitive.Int, 1) ||
                                        Enclosing.isMethod(method, "compare", JavaType.Primitive.Int, 2))) {
                    return r;
                }
                J.Literal one = new J.Literal(randomId(), Space.EMPTY, Markers.EMPTY, 1, "1", null, JavaType.Primitive.Int);
                return r.withExpression(new J.Unary(randomId(), value.getPrefix(), Markers.EMPTY,
                        JLeftPadded.build(J.Unary.Type.Negative), one, JavaType.Primitive.Int));
            }
        };
    }

    private static boolean isIntegerMinValue(Expression expression) {
        JavaType.Variable field = null;
        if (expression instanceof J.FieldAccess fieldAccess) {
            field = fieldAccess.getName().getFieldType();
        } else if (expression instanceof J.Identifier identifier) {
            field = identifier.getFieldType();
        }
        return field != null && "MIN_VALUE".equals(field.getName()) && TypeUtils.isOfClassType(field.getOwner(), "java.lang.Integer");
    }
}
