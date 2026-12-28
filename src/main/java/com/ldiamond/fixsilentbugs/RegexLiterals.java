package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Finds string literals used as regular expressions and rewrites them, for the regex recipes. A regex counts when it is the
 * first argument of {@code Pattern.compile}, {@code Pattern.matches}, {@code String.matches}, {@code split},
 * {@code replaceAll} or {@code replaceFirst}.
 */
abstract class RegexLiterals extends Recipe {

    private static final MethodMatcher COMPILE_WITH_FLAGS = new MethodMatcher("java.util.regex.Pattern compile(java.lang.String, int)");
    private static final List<MethodMatcher> REGEX_METHODS = Arrays.asList(
            new MethodMatcher("java.util.regex.Pattern compile(java.lang.String)"),
            COMPILE_WITH_FLAGS,
            new MethodMatcher("java.util.regex.Pattern matches(java.lang.String, java.lang.CharSequence)"),
            new MethodMatcher("java.lang.String matches(java.lang.String)"),
            new MethodMatcher("java.lang.String split(java.lang.String)"),
            new MethodMatcher("java.lang.String split(java.lang.String, int)"),
            new MethodMatcher("java.lang.String replaceAll(java.lang.String, java.lang.String)"),
            new MethodMatcher("java.lang.String replaceFirst(java.lang.String, java.lang.String)"));

    /**
     * Rewrites the parsed regex. {@code flags} are the names of the {@code Pattern} flags the call passes, such as
     * {@code CASE_INSENSITIVE}. The parsed form is only offered when no flag changes how the regex is read.
     */
    abstract Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags);

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (!takesRegex(m)) {
                    return m;
                }
                Set<String> flags = flags(m);
                if (flags == null || flags.contains("LITERAL") || flags.contains("COMMENTS")) {
                    return m;
                }
                return m.withArguments(Objects.requireNonNull(
                    ListUtils.mapFirst(m.getArguments(), regex -> rewriteLiteral(regex, flags))));
            }
        };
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
     * The {@code Pattern} flags a call passes, by name: none for the methods without a flags argument, and null when the
     * flags are not a combination of {@code Pattern} constants that can be read.
     */
    static @Nullable Set<String> flags(J.MethodInvocation method) {
        Set<String> flags = new HashSet<>();
        if (COMPILE_WITH_FLAGS.matches(method) && !collectFlags(method.getArguments().get(1), flags)) {
            return null;
        }
        return flags;
    }

    private static boolean collectFlags(Expression expression, Set<String> flags) {
        if (expression instanceof J.Binary binary && binary.getOperator() == J.Binary.Type.BitOr) {
            return collectFlags(binary.getLeft(), flags) && collectFlags(binary.getRight(), flags);
        }
        if (expression instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
            return collectFlags(inside, flags);
        }
        if (expression instanceof J.Literal literal && Integer.valueOf(0).equals(literal.getValue())) {
            return true;
        }
        JavaType.Variable field = FieldModifiers.fieldOf(expression);
        if (field != null && field.getOwner() instanceof JavaType.FullyQualified owner &&
            "java.util.regex.Pattern".equals(owner.getFullyQualifiedName())) {
            flags.add(field.getName());
            return true;
        }
        return false;
    }

    /*
     * A string literal whose regex the rewrite changes, as a new literal with the new regex; otherwise the expression as
     * it was. Literals written with Unicode escapes, text blocks and regexes using the comments or literal inline flags
     * are left alone, as are rewrites that would not compile.
     */
    private Expression rewriteLiteral(Expression expression, Set<String> flags) {
        if (!(expression instanceof J.Literal literal) || !(literal.getValue() instanceof String regex) ||
            literal.getValueSource() == null || !literal.getValueSource().startsWith("\"") ||
            literal.getValueSource().startsWith("\"\"\"") || literal.getValueSource().contains("\\u") ||
            Regex.hasInlineFlag(regex, "x")) {
            return expression;
        }
        Regex.Alternation parsed = Regex.parse(regex);
        if (parsed == null || !parsed.print().equals(regex)) {
            return expression;
        }
        String rewritten = rewrite(parsed, flags).print();
        if (rewritten.equals(regex) || !compiles(rewritten)) {
            return expression;
        }
        return literal.withValue(rewritten).withValueSource(javaString(rewritten));
    }

    private static boolean compiles(String regex) {
        try {
            Pattern.compile(regex);
            return true;
        } catch (PatternSyntaxException e) {
            return false;
        }
    }

    /**
     * Whether two character classes match exactly the same characters of the Basic Multilingual Plane under the flags,
     * checked character by character. Used to confirm that a rewritten class means what the old one did.
     */
    static boolean sameCharacters(String oldClass, String newClass, Set<String> flags) {
        int bits = 0;
        if (flags.contains("CASE_INSENSITIVE")) {
            bits |= Pattern.CASE_INSENSITIVE;
        }
        if (flags.contains("UNICODE_CASE")) {
            bits |= Pattern.UNICODE_CASE;
        }
        if (flags.contains("UNICODE_CHARACTER_CLASS")) {
            bits |= Pattern.UNICODE_CHARACTER_CLASS;
        }
        try {
            Pattern before = Pattern.compile(oldClass, bits);
            Pattern after = Pattern.compile(newClass, bits);
            for (char c = 0; c < Character.MAX_VALUE; c++) {
                String text = String.valueOf(c);
                if (before.matcher(text).matches() != after.matcher(text).matches()) {
                    return false;
                }
            }
            return true;
        } catch (PatternSyntaxException e) {
            return false;
        }
    }

    /*
     * The Java source of a string literal holding the text.
     */
    static String javaString(String text) {
        StringBuilder source = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\' -> source.append("\\\\");
                case '"' -> source.append("\\\"");
                case '\n' -> source.append("\\n");
                case '\r' -> source.append("\\r");
                case '\t' -> source.append("\\t");
                case '\f' -> source.append("\\f");
                case '\b' -> source.append("\\b");
                default -> {
                    if (c < 0x20 || c == 0x7f) {
                        source.append(String.format("\\u%04x", (int) c));
                    } else {
                        source.append(c);
                    }
                }
            }
        }
        return source.append('"').toString();
    }
}
