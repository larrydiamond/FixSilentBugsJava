package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Set;

/**
 * {@code BigDecimal.equals} compares the scale as well as the value, so {@code new BigDecimal("2.0").equals(new
 * BigDecimal("2.00"))} is {@code false}. Code that means "the same number" silently takes the wrong branch whenever two
 * equal amounts were produced with different scales, which arithmetic and parsing do all the time.
 */
public class BigDecimalEqualsShouldBeCompareTo extends Recipe {

    private static final MethodMatcher EQUALS = new MethodMatcher("java.math.BigDecimal equals(java.lang.Object)");

    @Override
    public String getDisplayName() {
        return "`BigDecimal` values should be compared with `compareTo`, not `equals`";
    }

    @Override
    public String getDescription() {
        return "Replaces `a.equals(b)` with `a.compareTo(b) == 0` when both `a` and `b` are `BigDecimal`, so that 2.0 and 2.00 are " +
               "equal. Unlike `equals`, `compareTo` throws a `NullPointerException` when `b` is null, so calls with a `null` " +
               "literal argument are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9351");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!EQUALS.matches(m) || m.getSelect() == null) {
                    return m;
                }
                Expression argument = m.getArguments().get(0);
                if (!TypeUtils.isOfClassType(argument.getType(), "java.math.BigDecimal")) {
                    return m;
                }
                Object parent = getCursor().getParentTreeCursor().getValue();
                boolean needsParentheses = parent instanceof J.Unary || parent instanceof J.Binary ||
                                           parent instanceof J.InstanceOf || parent instanceof J.TypeCast ||
                                           parent instanceof J.MethodInvocation invocation && invocation.getSelect() == method ||
                                           parent instanceof J.FieldAccess;
                String code = needsParentheses ? "(#{any(java.math.BigDecimal)}.compareTo(#{any(java.math.BigDecimal)}) == 0)"
                                               : "#{any(java.math.BigDecimal)}.compareTo(#{any(java.math.BigDecimal)}) == 0";
                return JavaTemplate.builder(code)
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), m.getSelect(), argument);
            }
        };
    }
}
