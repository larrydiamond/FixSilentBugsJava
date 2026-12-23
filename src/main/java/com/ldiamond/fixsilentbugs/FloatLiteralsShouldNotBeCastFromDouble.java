package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.Collections;
import java.util.Set;

/**
 * {@code (float) 1.5} writes a {@code double} literal and converts it, where {@code 1.5f} says what is meant directly.
 */
public class FloatLiteralsShouldNotBeCastFromDouble extends Recipe {

    @Override
    public String getDisplayName() {
        return "`float` literals should be used instead of casting `double` literals";
    }

    @Override
    public String getDescription() {
        return "Replaces `(float) 1.5` with `1.5f`. Literals whose `float` value would differ from the cast's, which can happen " +
               "when rounding to `double` first moves the value, are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9386");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitTypeCast(J.TypeCast typeCast, ExecutionContext ctx) {
                J.TypeCast cast = (J.TypeCast) super.visitTypeCast(typeCast, ctx);
                if (cast.getClazz().getTree().getType() != JavaType.Primitive.Float ||
                    !(cast.getExpression() instanceof J.Literal literal) || literal.getType() != JavaType.Primitive.Double ||
                    literal.getValueSource() == null) {
                    return cast;
                }
                String source = literal.getValueSource();
                String digits = source.endsWith("d") || source.endsWith("D") ? source.substring(0, source.length() - 1) : source;
                float asFloat;
                try {
                    asFloat = Float.parseFloat(digits);
                } catch (NumberFormatException e) {
                    return cast;
                }
                if (Float.floatToIntBits(asFloat) != Float.floatToIntBits((float) Double.parseDouble(digits))) {
                    return cast;
                }
                return literal.withPrefix(cast.getPrefix()).withValue(asFloat).withValueSource(digits + "f")
                        .withType(JavaType.Primitive.Float);
            }
        };
    }
}
