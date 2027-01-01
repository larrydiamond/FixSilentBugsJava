package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * {@code Math.abs(key.hashCode()) % buckets} looks like it is never negative, but {@code Math.abs(Integer.MIN_VALUE)} is
 * {@code Integer.MIN_VALUE}. About one hash code in four billion gives a negative index, and the code fails far from the
 * cause, for one key only.
 */
public class RemaindersOfHashCodesAndRandomNumbersShouldUseFloorMod extends Recipe {

    private static final MethodMatcher ABS = new MethodMatcher("java.lang.Math abs(..)");
    private static final List<MethodMatcher> UNBOUNDED_INTEGERS = Arrays.asList(
            new MethodMatcher("java.lang.Object hashCode()", true),
            new MethodMatcher("java.util.Objects hashCode(java.lang.Object)"),
            new MethodMatcher("java.util.Objects hash(..)"),
            new MethodMatcher("java.util.Arrays hashCode(..)"),
            new MethodMatcher("java.lang.System identityHashCode(java.lang.Object)"),
            new MethodMatcher("java.util.Random nextInt()", true),
            new MethodMatcher("java.util.Random nextLong()", true));

    @Override
    public String getDisplayName() {
        return "Remainders of hash codes and random numbers should use `Math.floorMod`, not `Math.abs`";
    }

    @Override
    public String getDescription() {
        return "Replaces `Math.abs(x) % n` with `Math.floorMod(x, n)` when `x` is a hash code or an unbounded `nextInt()` or " +
               "`nextLong()`, which can be `Integer.MIN_VALUE` or `Long.MIN_VALUE`, whose absolute value is still negative. For " +
               "a positive `n` the result is the same, except that it is never negative.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2676");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitBinary(J.Binary binary, ExecutionContext ctx) {
                J.Binary b = (J.Binary) super.visitBinary(binary, ctx);
                if (b.getOperator() != J.Binary.Type.Modulo || isNegativeOrZero(b.getRight()) ||
                    !(Expressions.unwrap(b.getLeft()) instanceof J.MethodInvocation abs) || !ABS.matches(abs)) {
                    return b;
                }
                Expression value = abs.getArguments().get(0);
                if (!(Expressions.unwrap(value) instanceof J.MethodInvocation call) ||
                    UNBOUNDED_INTEGERS.stream().noneMatch(matcher -> matcher.matches(call))) {
                    return b;
                }
                return JavaTemplate.builder("Math.floorMod(#{any(" + integerType(value) + ")}, #{any(" + integerType(b.getRight()) + ")})")
                        .build()
                        .apply(getCursor(), b.getCoordinates().replace(), value, b.getRight());
            }
        };
    }

    private static String integerType(Expression expression) {
        return expression.getType() == JavaType.Primitive.Long ? "long" : "int";
    }

    /*
     * A divisor written as a negative number or as zero: floorMod takes the sign of the divisor, where % took the sign of
     * the dividend.
     */
    private static boolean isNegativeOrZero(Expression expression) {
        Expression e = Expressions.unwrap(expression);
        if (e instanceof J.Unary unary && unary.getOperator() == J.Unary.Type.Negative) {
            return true;
        }
        return e instanceof J.Literal literal && literal.getValue() instanceof Number value && value.longValue() <= 0;
    }
}
