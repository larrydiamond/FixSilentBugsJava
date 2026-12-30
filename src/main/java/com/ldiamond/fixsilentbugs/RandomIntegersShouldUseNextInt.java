package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Set;

/**
 * {@code (int) (random.nextDouble() * n)} looks like a number from 0 to n - 1 chosen evenly, but rounding in the
 * multiplication makes some values slightly more likely than others. {@code random.nextInt(n)} is exactly uniform.
 */
public class RandomIntegersShouldUseNextInt extends Recipe {

    @Override
    public String getDisplayName() {
        return "Random integers should come from `nextInt`, not from scaling `nextDouble`";
    }

    @Override
    public String getDescription() {
        return "Replaces `(int) (random.nextDouble() * n)` and `(int) (random.nextFloat() * n)` with `random.nextInt(n)` for " +
               "`java.util.Random` and its subclasses, such as `SecureRandom` and `ThreadLocalRandom`. Only positive integer " +
               "literal bounds are changed, because `nextInt` throws for a bound of zero or less, where the cast returned 0.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2140");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitTypeCast(J.TypeCast typeCast, ExecutionContext ctx) {
                J.TypeCast cast = (J.TypeCast) super.visitTypeCast(typeCast, ctx);
                if (cast.getClazz().getTree().getType() != JavaType.Primitive.Int) {
                    return cast;
                }
                Expression[] arguments = nextIntArguments(unwrap(cast.getExpression()));
                if (arguments == null) {
                    return cast;
                }
                return JavaTemplate.builder("#{any(java.util.Random)}.nextInt(#{any(int)})")
                        .build()
                        .apply(getCursor(), cast.getCoordinates().replace(), (Object[]) arguments);
            }
        };
    }

    /*
     * The expression inside any number of parentheses.
     */
    private static Expression unwrap(Expression expression) {
        if (expression instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
            return unwrap(inside);
        }
        if (expression instanceof J.ControlParentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
            return unwrap(inside);
        }
        return expression;
    }

    /*
     * For "random.nextDouble() * n" or "n * random.nextDouble()", with n a positive int literal: the Random and the bound to
     * pass to nextInt. Otherwise null.
     */
    private static Expression @Nullable [] nextIntArguments(Expression expression) {
        if (!(expression instanceof J.Binary product) || product.getOperator() != J.Binary.Type.Multiplication) {
            return null;
        }
        J.MethodInvocation random = randomCall(product.getLeft());
        J.Literal bound = positiveIntLiteral(product.getRight());
        if (random == null || bound == null) {
            random = randomCall(product.getRight());
            bound = positiveIntLiteral(product.getLeft());
        }
        if (random == null || bound == null || random.getSelect() == null) {
            return null;
        }
        return new Expression[]{random.getSelect(), bound.withPrefix(Space.EMPTY)};
    }

    private static J.@Nullable MethodInvocation randomCall(Expression expression) {
        if (expression instanceof J.MethodInvocation method && method.getArguments().stream().allMatch(J.Empty.class::isInstance) &&
            ("nextDouble".equals(method.getSimpleName()) || "nextFloat".equals(method.getSimpleName())) &&
            method.getSelect() != null && TypeUtils.isAssignableTo("java.util.Random", method.getSelect().getType())) {
            return method;
        }
        return null;
    }

    private static J.@Nullable Literal positiveIntLiteral(Expression expression) {
        if (expression instanceof J.Literal literal && literal.getValue() instanceof Integer value && value > 0) {
            return literal;
        }
        return null;
    }
}
