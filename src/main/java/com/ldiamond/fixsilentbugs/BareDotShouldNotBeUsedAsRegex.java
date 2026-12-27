package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * In a regular expression {@code "."} matches any character, not a dot. So {@code "a.b.c".split(".")} returns an empty
 * array and {@code version.replaceAll(".", "_")} replaces every character, with no error to say so.
 */
public class BareDotShouldNotBeUsedAsRegex extends Recipe {

    @Override
    public String getDisplayName() {
        return "A bare `\".\"` should not be used as a regular expression";
    }

    @Override
    public String getDescription() {
        return "Replaces the regular expression `\".\"` with `\"\\\\.\"` in `String.split`, `replaceAll` and `replaceFirst`, " +
               "where a lone dot matches every character instead of a dot.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9353");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (!RegexArguments.takesRegex(m)) {
                    return m;
                }
                return m.withArguments(Objects.requireNonNull(ListUtils.mapFirst(m.getArguments(), BareDotShouldNotBeUsedAsRegex::escapeDot)));
            }
        };
    }

    private static Expression escapeDot(Expression regex) {
        if (regex instanceof J.Literal literal && ".".equals(literal.getValue())) {
            return RegexArguments.escapedLiteral(literal, ".");
        }
        return regex;
    }
}
