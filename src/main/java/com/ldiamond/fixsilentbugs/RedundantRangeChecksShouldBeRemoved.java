package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * In {@code x >= 0 && x >= 5 && x <= 100} the check {@code x >= 0} can never decide the result: whenever it fails,
 * {@code x >= 5} fails too. A reader has to work that out, and the extra bound suggests a range the code doesn't check.
 * <p>
 * Only {@code &&} chains of comparisons between a primitive local variable, parameter or field of {@code this} and a
 * numeric literal are simplified. A check that comes before the one that implies it is only removed when everything
 * between them is also such a comparison, so that removing it can't let a call with side effects, or one that throws,
 * run where it didn't before.
 */
public class RedundantRangeChecksShouldBeRemoved extends Recipe {

    private static final BigDecimal FLOAT_EXACT_LIMIT = BigDecimal.valueOf(1L << 24);

    @Override
    public String getDisplayName() {
        return "Range checks implied by another check should be removed";
    }

    @Override
    public String getDescription() {
        return "Removes a comparison such as `x >= 0` from an `&&` chain that also requires `x >= 5`, where the other " +
               "comparison of the same variable with a literal already implies it.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9392");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitBinary(J.Binary binary, ExecutionContext ctx) {
                J j = super.visitBinary(binary, ctx);
                if (!(j instanceof J.Binary b) || b.getOperator() != J.Binary.Type.And) {
                    return j;
                }
                List<Expression> conjuncts = new ArrayList<>();
                flatten(b, conjuncts);
                Set<Integer> redundant = redundant(conjuncts);
                Expression simplified = redundant.isEmpty() ? null : without(b, conjuncts.size() - 1, redundant);
                return simplified == null ? b : simplified;
            }
        };
    }

    private static void flatten(Expression expression, List<Expression> conjuncts) {
        if (expression instanceof J.Binary b && b.getOperator() == J.Binary.Type.And) {
            flatten(b.getLeft(), conjuncts);
            conjuncts.add(b.getRight());
        } else {
            conjuncts.add(expression);
        }
    }

    /*
     * The positions of the conjuncts that another conjunct implies and that can be removed without changing what runs.
     */
    private static Set<Integer> redundant(List<Expression> conjuncts) {
        List<@Nullable Bound> bounds = new ArrayList<>(conjuncts.size());
        for (Expression conjunct : conjuncts) {
            bounds.add(Bound.of(conjunct));
        }
        Set<Integer> redundant = new HashSet<>();
        for (int w = 0; w < bounds.size(); w++) {
            Bound weaker = bounds.get(w);
            if (weaker == null) {
                continue;
            }
            for (int s = 0; s < bounds.size(); s++) {
                Bound stronger = bounds.get(s);
                if (s != w && stronger != null && stronger.implies(weaker) && (!weaker.implies(stronger) || s < w) &&
                    (s < w || onlyBoundsBetween(bounds, w, s))) {
                    redundant.add(w);
                    break;
                }
            }
        }
        return redundant;
    }

    private static boolean onlyBoundsBetween(List<@Nullable Bound> bounds, int from, int to) {
        for (int i = from + 1; i < to; i++) {
            if (bounds.get(i) == null) {
                return false;
            }
        }
        return true;
    }

    /*
     * The chain whose last conjunct is at position last, without the conjuncts at the removed positions, or null when
     * they are all removed.
     */
    private static @Nullable Expression without(Expression chain, int last, Set<Integer> removed) {
        if (last == 0) {
            return removed.contains(0) ? null : chain;
        }
        J.Binary b = (J.Binary) chain;
        Expression left = without(b.getLeft(), last - 1, removed);
        if (removed.contains(last)) {
            return left == null ? null : left.withPrefix(b.getPrefix());
        }
        if (left == null) {
            return b.getRight().withPrefix(b.getPrefix());
        }
        return left == b.getLeft() ? b : b.withLeft(left);
    }

    /**
     * A comparison {@code subject > value}, {@code subject >= value}, {@code subject < value} or
     * {@code subject <= value}, written with the subject on either side.
     */
    private record Bound(Expression subject, boolean lower, boolean inclusive, BigDecimal value) {

        static @Nullable Bound of(Expression expression) {
            if (!(Expressions.unwrap(expression) instanceof J.Binary b)) {
                return null;
            }
            boolean greater = b.getOperator() == J.Binary.Type.GreaterThan || b.getOperator() == J.Binary.Type.GreaterThanOrEqual;
            boolean less = b.getOperator() == J.Binary.Type.LessThan || b.getOperator() == J.Binary.Type.LessThanOrEqual;
            if (!greater && !less) {
                return null;
            }
            boolean inclusive = b.getOperator() == J.Binary.Type.GreaterThanOrEqual || b.getOperator() == J.Binary.Type.LessThanOrEqual;
            Expression left = Expressions.unwrap(b.getLeft());
            Expression right = Expressions.unwrap(b.getRight());
            if (isSubject(left)) {
                BigDecimal value = value(right, Expressions.primitive(left.getType()));
                return value == null ? null : new Bound(left, greater, inclusive, value);
            }
            if (isSubject(right)) {
                BigDecimal value = value(left, Expressions.primitive(right.getType()));
                return value == null ? null : new Bound(right, less, inclusive, value);
            }
            return null;
        }

        /*
         * Whether this bound holding means the other one holds too.
         */
        boolean implies(Bound other) {
            if (lower != other.lower || !SemanticallyEqual.areEqual(subject, other.subject)) {
                return false;
            }
            int comparison = value.compareTo(other.value);
            if (comparison == 0) {
                return other.inclusive || !inclusive;
            }
            return lower ? comparison > 0 : comparison < 0;
        }

        /*
         * A local variable, parameter or field of this, read without side effects or exceptions, of a numeric primitive type.
         */
        private static boolean isSubject(Expression expression) {
            boolean name = expression instanceof J.Identifier identifier && identifier.getFieldType() != null ||
                           expression instanceof J.FieldAccess field && field.getTarget() instanceof J.Identifier target &&
                           "this".equals(target.getSimpleName());
            JavaType.Primitive type = Expressions.primitive(expression.getType());
            return name && type != null && type != JavaType.Primitive.Boolean && type != JavaType.Primitive.Char &&
                   type.isNumeric();
        }

        /*
         * The exact value the subject is compared with, or null when the expression isn't a numeric literal or the
         * comparison would round it.
         */
        private static @Nullable BigDecimal value(Expression expression, JavaType.@Nullable Primitive subjectType) {
            boolean negative = false;
            Expression e = expression;
            if (e instanceof J.Unary unary && unary.getOperator() == J.Unary.Type.Negative) {
                negative = true;
                e = Expressions.unwrap(unary.getExpression());
            }
            if (!(e instanceof J.Literal literal) || !(literal.getValue() instanceof Number number) || subjectType == null) {
                return null;
            }
            BigDecimal value;
            if (number instanceof Integer || number instanceof Long) {
                value = BigDecimal.valueOf(number.longValue());
                if (subjectType == JavaType.Primitive.Float && value.abs().compareTo(FLOAT_EXACT_LIMIT) > 0 ||
                    subjectType == JavaType.Primitive.Double && number instanceof Long) {
                    return null;
                }
            } else if (subjectType == JavaType.Primitive.Double || subjectType == JavaType.Primitive.Float && number instanceof Float) {
                // The shortest decimal that reads back as the same double: distinct doubles keep their order, and
                // one equals an integer literal only when it is that integer, which is all the comparisons need.
                value = BigDecimal.valueOf(number.doubleValue());
            } else {
                return null;
            }
            return negative ? value.negate() : value;
        }
    }
}
