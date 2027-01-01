package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.Collections;
import java.util.Set;

/**
 * In Java the remainder takes the sign of the dividend, so {@code -3 % 2} is {@code -1}. {@code x % 2 == 1} is
 * {@code false} for every negative odd number, and code that checks for odd numbers that way quietly treats them as even.
 */
public class OddnessChecksShouldWorkForNegativeNumbers extends Recipe {

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2197");
    }

    @Override
    public String getDisplayName() {
        return "Odd numbers should be found with `x % 2 != 0`, which also works for negative numbers";
    }

    @Override
    public String getDescription() {
        return "Replaces `x % 2 == 1` with `x % 2 != 0`, and `x % 2 != 1` with `x % 2 == 0`, so that negative odd numbers, " +
               "whose remainder is -1, are found too. A `char` operand, which is never negative, is left alone.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Binary visitBinary(J.Binary binary, ExecutionContext ctx) {
                J.Binary b = super.visitBinary(binary, ctx);
                J.Binary.Type flipped = flip(b.getOperator());
                if (flipped == null) {
                    return b;
                }
                if (isRemainderOfTwo(b.getLeft()) && isOne(b.getRight())) {
                    return b.withOperator(flipped).withRight(zero((J.Literal) b.getRight()));
                }
                if (isOne(b.getLeft()) && isRemainderOfTwo(b.getRight())) {
                    return b.withOperator(flipped).withLeft(zero((J.Literal) b.getLeft()));
                }
                return b;
            }
        };
    }

    private static J.Binary.@Nullable Type flip(J.Binary.Type operator) {
        if (operator == J.Binary.Type.Equal) {
            return J.Binary.Type.NotEqual;
        }
        return operator == J.Binary.Type.NotEqual ? J.Binary.Type.Equal : null;
    }

    private static boolean isRemainderOfTwo(Expression expression) {
        return Expressions.unwrap(expression) instanceof J.Binary remainder && remainder.getOperator() == J.Binary.Type.Modulo &&
               isLiteral(remainder.getRight(), 2) && remainder.getLeft().getType() != JavaType.Primitive.Char;
    }

    private static boolean isOne(Expression expression) {
        return expression instanceof J.Literal && isLiteral(expression, 1);
    }

    private static boolean isLiteral(Expression expression, long value) {
        return Expressions.unwrap(expression) instanceof J.Literal literal &&
               (literal.getValue() instanceof Integer || literal.getValue() instanceof Long) &&
               ((Number) literal.getValue()).longValue() == value;
    }

    private static J.Literal zero(J.Literal one) {
        boolean isLong = one.getValue() instanceof Long;
        return one.withValue(isLong ? 0L : 0).withValueSource(isLong ? "0L" : "0");
    }
}
