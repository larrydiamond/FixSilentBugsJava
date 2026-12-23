package com.ldiamond.fixsilentbugs;

import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.J;

import java.util.Arrays;
import java.util.List;

/**
 * The {@code String} methods whose first argument is a regular expression, although it is easily mistaken for plain text.
 */
final class RegexArguments {

    private static final List<MethodMatcher> REGEX_METHODS = Arrays.asList(
            new MethodMatcher("java.lang.String split(java.lang.String)"),
            new MethodMatcher("java.lang.String split(java.lang.String, int)"),
            new MethodMatcher("java.lang.String replaceAll(java.lang.String, java.lang.String)"),
            new MethodMatcher("java.lang.String replaceFirst(java.lang.String, java.lang.String)"));

    private RegexArguments() {
    }

    static boolean takesRegex(J.MethodInvocation method) {
        for (MethodMatcher matcher : REGEX_METHODS) {
            if (matcher.matches(method)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A string literal holding the escaped form of {@code text}, such as {@code "\\."} for {@code "."}.
     */
    static J.Literal escapedLiteral(J.Literal literal, String text) {
        return literal.withValue("\\" + text).withValueSource("\"\\\\" + text + "\"");
    }
}
