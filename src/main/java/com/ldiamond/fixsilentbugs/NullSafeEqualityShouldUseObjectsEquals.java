package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Set;

/**
 * {@code a != null ? a.equals(b) : b == null} is a null-safe equality check written out by hand. It is easy to get one
 * of the four cases wrong when writing or changing it, and {@code Objects.equals(a, b)} does exactly the same thing.
 */
public class NullSafeEqualityShouldUseObjectsEquals extends Recipe {

    private static final MethodMatcher EQUALS = new MethodMatcher("java.lang.Object equals(java.lang.Object)", true);

    @Override
    public String getDisplayName() {
        return "Null-safe equality checks should use `Objects.equals`";
    }

    @Override
    public String getDescription() {
        return "Replaces `a != null ? a.equals(b) : b == null` and `a == null ? b == null : a.equals(b)` with " +
               "`Objects.equals(a, b)`, which returns the same result in every case. Only operands that are names, literals " +
               "or field reads are changed, so nothing is evaluated a different number of times.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9390");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitTernary(J.Ternary ternary, ExecutionContext ctx) {
                J.Ternary t = (J.Ternary) super.visitTernary(ternary, ctx);
                Expression checked = nullChecked(t.getCondition(), J.Binary.Type.NotEqual);
                Expression equalsCall = t.getTruePart();
                Expression otherNullCheck = t.getFalsePart();
                if (checked == null) {
                    checked = nullChecked(t.getCondition(), J.Binary.Type.Equal);
                    equalsCall = t.getFalsePart();
                    otherNullCheck = t.getTruePart();
                }
                if (checked == null || !(Expressions.unwrap(equalsCall) instanceof J.MethodInvocation equals) ||
                    !EQUALS.matches(equals) || equals.getSelect() == null || !sameExpression(equals.getSelect(), checked)) {
                    return t;
                }
                Expression other = equals.getArguments().get(0);
                Expression nullChecked = nullChecked(otherNullCheck, J.Binary.Type.Equal);
                if (nullChecked == null || !sameExpression(nullChecked, other) || !Expressions.isSideEffectFree(checked) ||
                    !Expressions.isSideEffectFree(other)) {
                    return t;
                }
                maybeAddImport("java.util.Objects");
                return JavaTemplate.builder("Objects.equals(#{any(java.lang.Object)}, #{any(java.lang.Object)})")
                        .imports("java.util.Objects")
                        .build()
                        .apply(getCursor(), t.getCoordinates().replace(), checked, other);
            }
        };
    }

    /*
     * For "x == null", "null == x" or the same with !=: x. Otherwise null.
     */
    private static @Nullable Expression nullChecked(Expression expression, J.Binary.Type operator) {
        if (!(Expressions.unwrap(expression) instanceof J.Binary binary) || binary.getOperator() != operator) {
            return null;
        }
        if (isNull(binary.getRight()) && !isNull(binary.getLeft())) {
            return binary.getLeft();
        }
        return isNull(binary.getLeft()) && !isNull(binary.getRight()) ? binary.getRight() : null;
    }

    private static boolean isNull(Expression expression) {
        return Expressions.unwrap(expression) instanceof J.Literal literal && literal.getValue() == null &&
               "null".equals(literal.getValueSource());
    }

    private static boolean sameExpression(Expression a, Expression b) {
        return SemanticallyEqual.areEqual(Expressions.unwrap(a), Expressions.unwrap(b));
    }
}
