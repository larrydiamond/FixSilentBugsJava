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
 * {@code String.equals} is {@code true} only for another {@code String}, so {@code expected.equals(builder)} is
 * {@code false} even when the {@code StringBuilder} holds exactly the same characters. The comparison compiles, because
 * {@code equals} takes any {@code Object}, and silently never matches.
 */
public class StringsShouldBeComparedWithCharSequencesUsingContentEquals extends Recipe {

    private static final MethodMatcher STRING_EQUALS = new MethodMatcher("java.lang.String equals(java.lang.Object)");

    @Override
    public String getDescription() {
        return "Replaces `string.equals(sequence)` with `string.contentEquals(sequence)` when `sequence` is a `CharSequence` " +
               "other than `String`, such as a `StringBuilder`, `StringBuffer` or `CharBuffer`, which `equals` never matches. " +
               "Unlike `equals`, `contentEquals` throws a `NullPointerException` for a `null` argument.";
    }

    @Override
    public String getDisplayName() {
        return "Strings should be compared with other `CharSequence`s using `contentEquals`, not `equals`";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9394");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!STRING_EQUALS.matches(m) || m.getSelect() == null) {
                    return m;
                }
                Expression argument = m.getArguments().get(0);
                if (!TypeUtils.isAssignableTo("java.lang.CharSequence", argument.getType()) ||
                    TypeUtils.isOfClassType(argument.getType(), "java.lang.String")) {
                    return m;
                }
                return JavaTemplate.builder("#{any(java.lang.String)}.contentEquals(#{any(java.lang.CharSequence)})")
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), m.getSelect(), argument);
            }
        };
    }
}
