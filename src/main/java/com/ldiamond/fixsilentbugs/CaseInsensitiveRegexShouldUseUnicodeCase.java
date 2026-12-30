package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Without {@code UNICODE_CASE}, {@code CASE_INSENSITIVE} only folds ASCII letters, so {@code "(?i)é"} matches "é" but
 * not "É". A regex that spells out non-ASCII letters and asks for case-insensitive matching silently misses their
 * other case.
 */
public class CaseInsensitiveRegexShouldUseUnicodeCase extends Recipe {

    private static final MethodMatcher COMPILE_WITH_FLAGS = new MethodMatcher("java.util.regex.Pattern compile(java.lang.String, int)");
    private static final Pattern INLINE_FLAGS = Pattern.compile("\\(\\?([a-zA-Z]*)(-[a-zA-Z]*)?([:)])");

    @Override
    public String getDisplayName() {
        return "Case-insensitive regexes with non-ASCII letters should enable `UNICODE_CASE`";
    }

    @Override
    public String getDescription() {
        return "Adds `Pattern.UNICODE_CASE` to `Pattern.compile` calls with `CASE_INSENSITIVE`, and `u` to inline `(?i)` " +
               "flags, when the regex literal contains a letter outside ASCII, so that letter matches in either case.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S5866");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!RegexLiterals.takesRegex(m) || !(m.getArguments().get(0) instanceof J.Literal literal) ||
                    !(literal.getValue() instanceof String regex) || !hasNonAsciiLetter(regex) ||
                    literal.getValueSource() == null || literal.getValueSource().contains("\\u") ||
                    literal.getValueSource().startsWith("\"\"\"")) {
                    return m;
                }
                String withInlineFlag = withUnicodeCaseInline(regex);
                if (!withInlineFlag.equals(regex)) {
                    J.Literal rewritten = literal.withValue(withInlineFlag).withValueSource(RegexLiterals.javaString(withInlineFlag));
                    m = m.withArguments(Objects.requireNonNull(ListUtils.mapFirst(m.getArguments(), first -> rewritten)));
                }
                Set<String> flags = RegexLiterals.flags(m);
                if (COMPILE_WITH_FLAGS.matches(m) && flags != null && flags.contains("CASE_INSENSITIVE") &&
                    !flags.contains("UNICODE_CASE") && !flags.contains("UNICODE_CHARACTER_CLASS")) {
                    maybeAddImport("java.util.regex.Pattern");
                    return JavaTemplate.builder("Pattern.compile(#{any(java.lang.String)}, #{any(int)} | Pattern.UNICODE_CASE)")
                            .imports("java.util.regex.Pattern")
                            .build()
                            .apply(updateCursor(m), m.getCoordinates().replace(), m.getArguments().get(0), m.getArguments().get(1));
                }
                return m;
            }
        };
    }

    private static boolean hasNonAsciiLetter(String regex) {
        return regex.codePoints().anyMatch(c -> c > 127 && Character.isLetter(c));
    }

    /*
     * Adds u after i in each inline flag group that turns on i without u, as (?i) or (?is:..).
     */
    private static String withUnicodeCaseInline(String regex) {
        Matcher matcher = INLINE_FLAGS.matcher(regex);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String on = matcher.group(1);
            String replacement = matcher.group();
            if (on.contains("i") && !on.contains("u") && !on.contains("U")) {
                String off = matcher.group(2) == null ? "" : matcher.group(2);
                replacement = "(?" + on.replace("i", "iu") + off + matcher.group(3);
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
