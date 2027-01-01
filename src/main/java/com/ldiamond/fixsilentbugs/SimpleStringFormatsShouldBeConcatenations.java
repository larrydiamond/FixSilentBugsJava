package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * {@code String.format("%s/%s", directory, file)} parses a format string at run time to do what
 * {@code directory + "/" + file} does, and makes the reader parse it too. Formatting is worth it for widths, precision
 * and number styles; for plain {@code %s} it only adds work.
 */
public class SimpleStringFormatsShouldBeConcatenations extends Recipe {

    private static final MethodMatcher FORMAT = new MethodMatcher("java.lang.String format(java.lang.String, ..)");

    @Override
    public String getDisplayName() {
        return "`String.format` with only `%s` placeholders should be `String.valueOf` or concatenation";
    }

    @Override
    public String getDescription() {
        return "Replaces `String.format(\"%s\", x)` with `String.valueOf(x)`, and a format of `%s` placeholders joined by " +
               "literal text, such as `String.format(\"%s: %s\", key, value)`, with the concatenation " +
               "`key + \": \" + value`. Formats with any other specifier, placeholders next to each other, and arguments that " +
               "are arrays, `Formattable` or `null` are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9397");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!FORMAT.matches(m) || !(m.getArguments().get(0) instanceof J.Literal format) ||
                    !(format.getValue() instanceof String) || format.getValueSource() == null) {
                    return m;
                }
                List<Expression> values = m.getArguments().subList(1, m.getArguments().size());
                List<@Nullable String> pieces = pieces(format.getValueSource());
                if (pieces == null || pieces.stream().filter(Objects::isNull).count() != values.size() ||
                    values.isEmpty() || !values.stream().allMatch(SimpleStringFormatsShouldBeConcatenations::formatsAsItself)) {
                    return m;
                }
                if (pieces.size() == 1) {
                    return JavaTemplate.builder("String.valueOf(#{any()})")
                            .build()
                            .apply(getCursor(), m.getCoordinates().replace(), values.get(0));
                }
                StringBuilder code = new StringBuilder();
                int next = 0;
                for (String piece : pieces) {
                    if (!code.isEmpty()) {
                        code.append(" + ");
                    }
                    if (piece != null) {
                        code.append('"').append(piece).append('"');
                    } else {
                        code.append(bindsLooserThanPlus(values.get(next++)) ? "(#{any()})" : "#{any()}");
                    }
                }
                String concatenation = Expressions.replacementNeedsParentheses(getCursor()) ? "(" + code + ")" : code.toString();
                return JavaTemplate.builder(concatenation)
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), values.toArray());
            }
        };
    }

    /*
     * The format split into literal text, as it is written in the source, and placeholders, as null entries. Null when the
     * format has anything but %s and %%, a unicode escape, text the template would read as a placeholder, or two
     * placeholders in a row, which concatenation would add up as numbers.
     */
    private static @Nullable List<@Nullable String> pieces(String source) {
        if (!source.startsWith("\"") || source.startsWith("\"\"\"") || source.contains("\\u") || source.contains("#{")) {
            return null;
        }
        String body = source.substring(1, source.length() - 1);
        List<@Nullable String> pieces = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int i = 0;
        while (i < body.length()) {
            char c = body.charAt(i);
            boolean hasNext = i + 1 < body.length();
            if (c == '\\' && hasNext) {
                text.append(c).append(body.charAt(i + 1));
                i += 2;
            } else if (c != '%') {
                text.append(c);
                i++;
            } else if (hasNext && body.charAt(i + 1) == '%') {
                text.append('%');
                i += 2;
            } else if (hasNext && body.charAt(i + 1) == 's') {
                if (text.isEmpty() && !pieces.isEmpty() && pieces.get(pieces.size() - 1) == null) {
                    return null;
                }
                if (!text.isEmpty()) {
                    pieces.add(text.toString());
                    text.setLength(0);
                }
                pieces.add(null);
                i += 2;
            } else {
                return null;
            }
        }
        if (!text.isEmpty()) {
            pieces.add(text.toString());
        }
        return pieces;
    }

    /*
     * Whether %s prints the value the way concatenation does: not for null literals, values of unknown type, Formattable
     * objects, which format themselves, or arrays, which a single argument would spread over the placeholders.
     */
    private static boolean formatsAsItself(Expression value) {
        JavaType type = value.getType();
        if (type == null || type == JavaType.Primitive.Null || type instanceof JavaType.Unknown || type instanceof JavaType.Array) {
            return false;
        }
        return !TypeUtils.isAssignableTo("java.util.Formattable", type);
    }

    private static boolean bindsLooserThanPlus(Expression value) {
        return value instanceof J.Binary || value instanceof J.Ternary || value instanceof J.Assignment ||
               value instanceof J.AssignmentOperation || value instanceof J.Lambda || value instanceof J.InstanceOf ||
               value instanceof J.SwitchExpression;
    }
}
