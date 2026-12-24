package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * Two common regular expressions do something other than they appear to. {@code "|"} is an empty alternation, so
 * {@code "a|b".split("|")} splits between every character. {@code File.separator} is {@code "\"} on Windows, which is an
 * incomplete escape: the code works on Linux and macOS and throws {@code PatternSyntaxException} only on Windows.
 */
public class PipeAndFileSeparatorShouldBeQuotedInRegex extends Recipe {

    @Override
    public String getDisplayName() {
        return "`\"|\"` and `File.separator` should be quoted when used as regular expressions";
    }

    @Override
    public String getDescription() {
        return "In `String.split`, `replaceAll` and `replaceFirst`, replaces the regular expression `\"|\"` with `\"\\\\|\"` and " +
               "`File.separator` with `Pattern.quote(File.separator)`, so both match themselves on every platform.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2639");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!RegexArguments.takesRegex(m)) {
                    return m;
                }
                Expression regex = m.getArguments().get(0);
                if (regex instanceof J.Literal literal && "|".equals(literal.getValue())) {
                    return m.withArguments(Objects.requireNonNull(ListUtils.mapFirst(m.getArguments(),
                            first -> RegexArguments.escapedLiteral(literal, "|"))));
                }
                return m;
            }

            @Override
            public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
                J j = super.visitFieldAccess(fieldAccess, ctx);
                return j instanceof J.FieldAccess f ? quoteIfRegex(f) : j;
            }

            @Override
            public J visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
                J j = super.visitIdentifier(identifier, ctx);
                return j instanceof J.Identifier i ? quoteIfRegex(i) : j;
            }

            private J quoteIfRegex(Expression separator) {
                if (!isFileSeparator(separator) ||
                    !(getCursor().getParentTreeCursor().getValue() instanceof J.MethodInvocation method) ||
                    !RegexArguments.takesRegex(method) || method.getArguments().get(0) != separator) {
                    return separator;
                }
                maybeAddImport("java.util.regex.Pattern");
                return JavaTemplate.builder("Pattern.quote(#{any(java.lang.String)})")
                        .imports("java.util.regex.Pattern")
                        .build()
                        .apply(getCursor(), separator.getCoordinates().replace(), separator);
            }
        };
    }

    private static boolean isFileSeparator(Expression expression) {
        JavaType.Variable field = null;
        if (expression instanceof J.FieldAccess fieldAccess) {
            field = fieldAccess.getName().getFieldType();
        } else if (expression instanceof J.Identifier identifier) {
            field = identifier.getFieldType();
        }
        return field != null && "separator".equals(field.getName()) && TypeUtils.isOfClassType(field.getOwner(), "java.io.File");
    }
}
