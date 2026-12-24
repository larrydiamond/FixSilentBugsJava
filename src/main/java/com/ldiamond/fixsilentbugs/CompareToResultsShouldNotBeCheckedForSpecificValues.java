package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.Set;

import static org.openrewrite.Tree.randomId;

/**
 * {@code compareTo} and {@code compare} promise only the sign of their result, not that it is 1 or -1. {@code String},
 * {@code BigInteger} and many hand-written comparators return other values, so a check for exactly 1 or -1 is silently
 * false for some inputs that are in fact greater or smaller.
 */
public class CompareToResultsShouldNotBeCheckedForSpecificValues extends Recipe {

    private static final MethodMatcher COMPARE_TO = new MethodMatcher("java.lang.Comparable compareTo(..)", true);
    private static final MethodMatcher COMPARE = new MethodMatcher("java.util.Comparator compare(..)", true);

    @Override
    public String getDisplayName() {
        return "`compareTo` results should be checked for their sign, not for 1 or -1";
    }

    @Override
    public String getDescription() {
        return "Replaces `a.compareTo(b) == 1` with `a.compareTo(b) > 0`, `== -1` with `< 0`, `!= 1` with `<= 0` and " +
               "`!= -1` with `>= 0`, for `Comparable.compareTo` and `Comparator.compare`, which only promise the sign of their result.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2200");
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
                Expression comparison;
                Integer expected;
                if (isComparison(b.getLeft()) && (expected = plusOrMinusOne(b.getRight())) != null) {
                    comparison = b.getLeft();
                } else if (isComparison(b.getRight()) && (expected = plusOrMinusOne(b.getLeft())) != null) {
                    comparison = b.getRight().withPrefix(b.getLeft().getPrefix());
                } else {
                    return b;
                }
                J.Binary.Type operator = signCheck(expected > 0, b.getOperator() == J.Binary.Type.Equal);
                J.Literal zero = new J.Literal(randomId(), Space.SINGLE_SPACE, Markers.EMPTY, 0, "0", null, JavaType.Primitive.Int);
                return b.withLeft(comparison).withOperator(operator).withRight(zero);
            }
        };
    }

    /**
     * The comparison with 0 that means the same as {@code == 1} or {@code == -1}, or as {@code != 1} or {@code != -1}:
     * {@code == 1} is {@code > 0}, {@code != 1} is {@code <= 0}, {@code == -1} is {@code < 0} and {@code != -1} is {@code >= 0}.
     */
    private static J.Binary.Type signCheck(boolean positive, boolean equal) {
        if (positive) {
            return equal ? J.Binary.Type.GreaterThan : J.Binary.Type.LessThanOrEqual;
        }
        return equal ? J.Binary.Type.LessThan : J.Binary.Type.GreaterThanOrEqual;
    }

    private static boolean isComparison(Expression expression) {
        return COMPARE_TO.matches(expression) || COMPARE.matches(expression);
    }

    /**
     * 1 for the literal {@code 1}, -1 for {@code -1}, otherwise {@code null}.
     */
    private static @Nullable Integer plusOrMinusOne(Expression expression) {
        if (expression instanceof J.Literal literal && literal.getValue() instanceof Integer value && (value == 1 || value == -1)) {
            return value;
        }
        if (expression instanceof J.Unary unary && unary.getOperator() == J.Unary.Type.Negative &&
            unary.getExpression() instanceof J.Literal literal && Integer.valueOf(1).equals(literal.getValue())) {
            return -1;
        }
        return null;
    }
}
