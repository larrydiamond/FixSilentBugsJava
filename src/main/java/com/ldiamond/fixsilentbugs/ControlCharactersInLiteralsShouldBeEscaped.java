package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Set;

/**
 * A tab, a zero-width space or a non-breaking space typed straight into a string or character literal looks like
 * nothing, or like an ordinary space, so a reader can't see what the literal contains, and an editor or formatter may
 * silently replace it. Writing it as an escape sequence makes it visible and keeps it safe.
 * <p>
 * Text blocks are left alone: their whitespace is part of their layout.
 */
public class ControlCharactersInLiteralsShouldBeEscaped extends Recipe {

    @Override
    public String getDisplayName() {
        return "Control and invisible characters in literals should be escaped";
    }

    @Override
    public String getDescription() {
        return "Replaces tabs, control characters, invisible formatting characters such as zero-width spaces, and " +
               "whitespace other than the ordinary space typed directly into string and character literals with " +
               "escape sequences such as `\\t` and `\\u200B`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2479");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Literal visitLiteral(J.Literal literal, ExecutionContext ctx) {
                J.Literal l = super.visitLiteral(literal, ctx);
                String source = l.getValueSource();
                if (source == null || !(source.startsWith("\"") || source.startsWith("'")) || source.startsWith("\"\"\"")) {
                    return l;
                }
                String escaped = escaped(source);
                return escaped == null ? l : l.withValueSource(escaped);
            }
        };
    }

    /*
     * The literal's source with every character that needs it escaped, or null if none does.
     */
    static @Nullable String escaped(String source) {
        StringBuilder out = null;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            String escape = escape(c);
            if (escape != null) {
                if (out == null) {
                    out = new StringBuilder(source.length() + 8).append(source, 0, i);
                }
                out.append(escape);
            } else if (out != null) {
                out.append(c);
            }
        }
        return out == null ? null : out.toString();
    }

    private static @Nullable String escape(char c) {
        switch (c) {
            case ' ':
                return null;
            case '\t':
                return "\\t";
            case '\b':
                return "\\b";
            case '\f':
                return "\\f";
            default:
                break;
        }
        int type = Character.getType(c);
        boolean invisible = type == Character.CONTROL || type == Character.FORMAT ||
                            type == Character.SPACE_SEPARATOR || type == Character.LINE_SEPARATOR ||
                            type == Character.PARAGRAPH_SEPARATOR;
        // A raw line feed or carriage return can't be in a literal, and their unicode escapes would end it.
        if (!invisible || c == '\n' || c == '\r') {
            return null;
        }
        return String.format("\\u%04X", (int) c);
    }
}
