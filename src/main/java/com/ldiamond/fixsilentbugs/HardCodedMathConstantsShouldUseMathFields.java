package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.Collections;
import java.util.Set;

/**
 * A typed-in 3.14 or 2.718 is a rounded copy of a constant that {@code java.lang.Math} holds to full precision. Every
 * calculation that uses it carries the rounding error, which grows quietly as results are reused.
 */
public class HardCodedMathConstantsShouldUseMathFields extends Recipe {

    private static final String PI = "3.141592653589793";
    private static final String E = "2.718281828459045";

    @Override
    public String getDisplayName() {
        return "Hard-coded approximations of π and e should be `Math.PI` and `Math.E`";
    }

    @Override
    public String getDescription() {
        return "Replaces `double` literals that are π or e cut short, such as `3.14`, `3.14159` or `2.718`, with `Math.PI` or " +
               "`Math.E`. A literal counts when its digits are the start of the constant's digits and it has at least two " +
               "decimals for π and three for e. `float` literals and rounded values such as 3.1416 are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9133");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitLiteral(J.Literal literal, ExecutionContext ctx) {
                if (literal.getType() != JavaType.Primitive.Double || literal.getValueSource() == null) {
                    return literal;
                }
                String constant = constantFor(literal.getValueSource());
                if (constant == null) {
                    return literal;
                }
                return JavaTemplate.builder("Math." + constant)
                        .build()
                        .apply(getCursor(), literal.getCoordinates().replace());
            }
        };
    }

    private static @Nullable String constantFor(String source) {
        String digits = source.endsWith("d") || source.endsWith("D") ? source.substring(0, source.length() - 1) : source;
        if (digits.contains("_") || digits.contains("e") || digits.contains("E")) {
            return null;
        }
        if (isPrefixOf(digits, PI, 4)) {
            return "PI";
        }
        if (isPrefixOf(digits, E, 5)) {
            return "E";
        }
        return null;
    }

    private static boolean isPrefixOf(String digits, String constant, int minimumLength) {
        return digits.length() >= minimumLength && constant.startsWith(digits);
    }
}
