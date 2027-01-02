package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Set;

/**
 * {@code sb.toString().isEmpty()} and {@code "".equals(sb.toString())} copy the builder's contents into a new string only
 * to check whether there are any. Since Java 15 {@code StringBuilder} and {@code StringBuffer} answer the question directly
 * with {@code isEmpty()}.
 */
public class StringBuilderEmptinessShouldUseIsEmpty extends Recipe {

    private static final String STRING_BUILDER = "java.lang.StringBuilder";
    private static final String STRING_BUFFER = "java.lang.StringBuffer";
    private static final MethodMatcher TO_STRING = new MethodMatcher("java.lang.Object toString()", true);
    private static final MethodMatcher LENGTH = new MethodMatcher("java.lang.CharSequence length()", true);
    private static final MethodMatcher STRING_IS_EMPTY = new MethodMatcher("java.lang.String isEmpty()");
    private static final MethodMatcher STRING_EQUALS = new MethodMatcher("java.lang.String equals(java.lang.Object)");

    @Override
    public String getDisplayName() {
        return "`StringBuilder` and `StringBuffer` emptiness should be checked with `isEmpty()`";
    }

    @Override
    public String getDescription() {
        return "Replaces `sb.toString().isEmpty()`, `\"\".equals(sb.toString())`, `sb.toString().equals(\"\")` and " +
               "`sb.length() == 0` with `sb.isEmpty()`, and `sb.length() != 0` and `sb.length() > 0` with `!sb.isEmpty()`, " +
               "for a `StringBuilder` or `StringBuffer` in code for Java 15 or later.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3033");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesJavaVersion<>(15), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                Expression builder = null;
                if (STRING_IS_EMPTY.matches(m) && m.getSelect() != null) {
                    builder = builderOf(m.getSelect());
                } else if (STRING_EQUALS.matches(m) && m.getSelect() != null) {
                    if (isEmptyString(m.getSelect())) {
                        builder = builderOf(m.getArguments().get(0));
                    } else if (isEmptyString(m.getArguments().get(0))) {
                        builder = builderOf(m.getSelect());
                    }
                }
                return builder == null ? m : emptinessCheck(builder, false, m);
            }

            @Override
            public J visitBinary(J.Binary binary, ExecutionContext ctx) {
                J.Binary b = (J.Binary) super.visitBinary(binary, ctx);
                Expression builder = lengthOf(b.getLeft());
                boolean lengthOnLeft = builder != null;
                if (builder == null) {
                    builder = lengthOf(b.getRight());
                }
                Expression other = lengthOnLeft ? b.getRight() : b.getLeft();
                if (builder == null || !isZero(other)) {
                    return b;
                }
                J.Binary.Type operator = b.getOperator();
                if (operator == J.Binary.Type.Equal) {
                    return emptinessCheck(builder, false, b);
                }
                boolean greaterThanZero = lengthOnLeft ? operator == J.Binary.Type.GreaterThan : operator == J.Binary.Type.LessThan;
                if (operator == J.Binary.Type.NotEqual || greaterThanZero) {
                    return emptinessCheck(builder, true, b);
                }
                return b;
            }

            private J emptinessCheck(Expression builder, boolean negated, J replaced) {
                String type = TypeUtils.isAssignableTo(STRING_BUFFER, builder.getType()) ?
                        STRING_BUFFER : STRING_BUILDER;
                return JavaTemplate.builder((negated ? "!" : "") + "#{any(" + type + ")}.isEmpty()")
                        .build()
                        .apply(getCursor(), ((Expression) replaced).getCoordinates().replace(), builder);
            }
        });
    }

    /*
     * For sb.toString() on a StringBuilder or StringBuffer: sb. Otherwise null.
     */
    private static @Nullable Expression builderOf(Expression expression) {
        if (Expressions.unwrap(expression) instanceof J.MethodInvocation toString && TO_STRING.matches(toString) &&
            toString.getSelect() != null && isBuilder(toString.getSelect())) {
            return toString.getSelect();
        }
        return null;
    }

    /*
     * For sb.length() or sb.toString().length() on a StringBuilder or StringBuffer: sb. Otherwise null.
     */
    private static @Nullable Expression lengthOf(Expression expression) {
        if (!(Expressions.unwrap(expression) instanceof J.MethodInvocation length) || !LENGTH.matches(length) ||
            length.getSelect() == null) {
            return null;
        }
        return isBuilder(length.getSelect()) ? length.getSelect() : builderOf(length.getSelect());
    }

    private static boolean isBuilder(Expression expression) {
        return TypeUtils.isAssignableTo(STRING_BUILDER, expression.getType()) ||
               TypeUtils.isAssignableTo(STRING_BUFFER, expression.getType());
    }

    private static boolean isEmptyString(Expression expression) {
        return Expressions.unwrap(expression) instanceof J.Literal literal && "".equals(literal.getValue());
    }

    private static boolean isZero(Expression expression) {
        return Expressions.unwrap(expression) instanceof J.Literal literal && Integer.valueOf(0).equals(literal.getValue());
    }
}
