package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.openrewrite.Tree.randomId;

/**
 * {@code Integer.valueOf(count).intValue()} boxes an {@code int} only to unbox it on the same line, and
 * {@code Double.valueOf(ratio).intValue()} is a cast written the long way. The wrapper adds an allocation and hides what
 * the expression does.
 */
public class ValuesShouldNotBeBoxedOnlyToBeUnboxed extends Recipe {

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2153");
    }

    @Override
    public String getDisplayName() {
        return "Primitive values should not be boxed only to be unboxed";
    }

    @Override
    public String getDescription() {
        return "Replaces `Integer.valueOf(i).intValue()` and `new Integer(i).intValue()` on an `int` with `i`, and the same " +
               "for the other wrapper classes; when the unboxing method is for another primitive type, as in " +
               "`Double.valueOf(d).intValue()`, with the cast `(int) d` that it performs.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                Boxing.Wrapper unboxed = Boxing.unboxing(m.getSimpleName());
                if (unboxed == null || m.getSelect() == null || !m.getArguments().stream().allMatch(J.Empty.class::isInstance)) {
                    return m;
                }
                Boxing.Wrapper boxed = Boxing.boxedWrapper(m.getSelect());
                List<Expression> arguments = Boxing.boxedArguments(m.getSelect());
                if (boxed == null || arguments == null || arguments.size() != 1 ||
                    arguments.get(0).getType() != boxed.primitive() || !isConvertible(boxed, unboxed)) {
                    return m;
                }
                Expression value = arguments.get(0);
                if (boxed == unboxed) {
                    return parenthesizedUnlessPrimary(value).withPrefix(m.getPrefix());
                }
                return new J.TypeCast(randomId(), m.getPrefix(), Markers.EMPTY,
                        new J.ControlParentheses<TypeTree>(randomId(), Space.EMPTY, Markers.EMPTY,
                                JRightPadded.build(new J.Primitive(randomId(), Space.EMPTY, Markers.EMPTY, unboxed.primitive()))),
                        parenthesizedUnlessPrimary(value).withPrefix(Space.SINGLE_SPACE));
            }
        };
    }

    /*
     * Number's intValue() and its siblings convert between the numeric types; Boolean and Character only unbox themselves.
     */
    private static boolean isConvertible(Boxing.Wrapper boxed, Boxing.Wrapper unboxed) {
        if (boxed == unboxed) {
            return true;
        }
        return isNumber(boxed) && isNumber(unboxed);
    }

    private static boolean isNumber(Boxing.Wrapper wrapper) {
        return !"java.lang.Boolean".equals(wrapper.className()) && !"java.lang.Character".equals(wrapper.className());
    }

    private static Expression parenthesizedUnlessPrimary(Expression value) {
        if (value instanceof J.Identifier || value instanceof J.Literal || value instanceof J.FieldAccess ||
            value instanceof J.MethodInvocation || value instanceof J.ArrayAccess || value instanceof J.Parentheses) {
            return value;
        }
        return new J.Parentheses<>(randomId(), value.getPrefix(), Markers.EMPTY, JRightPadded.build(value.withPrefix(Space.EMPTY)));
    }
}
