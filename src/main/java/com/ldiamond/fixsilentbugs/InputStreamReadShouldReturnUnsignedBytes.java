package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JLeftPadded;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.Set;

import static org.openrewrite.Tree.randomId;

/**
 * {@code InputStream.read()} returns a byte as a number from 0 to 255, and -1 at the end of the stream. Returning a
 * {@code byte} widens it with its sign, so every byte from 0x80 up comes back as a negative number, and the first one
 * that is 0xFF looks exactly like the end of the stream.
 */
public class InputStreamReadShouldReturnUnsignedBytes extends Recipe {

    @Override
    public String getDisplayName() {
        return "`InputStream.read()` implementations should return unsigned bytes";
    }

    @Override
    public String getDescription() {
        return "In a `read()` method of an `InputStream` subclass, masks a returned `byte` with `& 0xFF`, so that bytes from " +
               "0x80 to 0xFF are returned as 128 to 255 instead of as negative numbers, and 0xFF is not mistaken for the end " +
               "of the stream.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S4517");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Return visitReturn(J.Return aReturn, ExecutionContext ctx) {
                J.Return r = super.visitReturn(aReturn, ctx);
                J.MethodDeclaration method = Enclosing.method(getCursor());
                if (r.getExpression() == null || method == null || !Enclosing.isMethod(method, "read", JavaType.Primitive.Int, 0) ||
                    method.getMethodType() == null ||
                    !TypeUtils.isAssignableTo("java.io.InputStream", method.getMethodType().getDeclaringType())) {
                    return r;
                }
                return r.withExpression(unsigned(r.getExpression()));
            }
        };
    }

    private static Expression unsigned(Expression expression) {
        if (expression instanceof J.Ternary ternary) {
            return ternary.withTruePart(unsigned(ternary.getTruePart())).withFalsePart(unsigned(ternary.getFalsePart()));
        }
        if (expression instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof J.Ternary ternary) {
            Expression inside = unsigned(ternary);
            return inside == ternary ? expression : new J.Parentheses<>(parentheses.getId(), parentheses.getPrefix(), parentheses.getMarkers(),
                    JRightPadded.build(inside).withAfter(parentheses.getPadding().getTree().getAfter()));
        }
        if (expression.getType() != JavaType.Primitive.Byte) {
            return expression;
        }
        Expression operand = expression instanceof J.Assignment || expression instanceof J.AssignmentOperation ?
                new J.Parentheses<>(randomId(), Space.EMPTY, Markers.EMPTY, JRightPadded.build(expression.withPrefix(Space.EMPTY))) :
                expression.withPrefix(Space.EMPTY);
        J.Literal mask = new J.Literal(randomId(), Space.SINGLE_SPACE, Markers.EMPTY, 0xFF, "0xFF", null, JavaType.Primitive.Int);
        return new J.Binary(randomId(), expression.getPrefix(), Markers.EMPTY, operand,
                JLeftPadded.build(J.Binary.Type.BitAnd).withBefore(Space.SINGLE_SPACE), mask, JavaType.Primitive.Int);
    }
}
