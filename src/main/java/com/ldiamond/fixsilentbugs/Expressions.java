package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

/**
 * Helpers for looking at expressions and for putting a new expression where an old one was.
 */
final class Expressions {

    private Expressions() {
    }

    /**
     * The expression inside any number of parentheses, including those around the operand of a cast.
     */
    static Expression unwrap(Expression expression) {
        Expression current = expression;
        while (true) {
            if (current instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
                current = inside;
            } else if (current instanceof J.ControlParentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
                current = inside;
            } else {
                return current;
            }
        }
    }

    /**
     * Whether evaluating the expression once more, once less or at another time can't change what the program does: a
     * literal, a name, or a field read through names, such as {@code this.value} or {@code other.left.size}.
     */
    static boolean isSideEffectFree(Expression expression) {
        Expression e = unwrap(expression);
        if (e instanceof J.Literal || e instanceof J.Identifier) {
            return true;
        }
        return e instanceof J.FieldAccess field && isSideEffectFree(field.getTarget());
    }

    /**
     * Whether an expression that is not a single primary, such as {@code a + b} or {@code a ? b : c}, needs parentheses to
     * take the place of the cursor's tree: as an operand, the target of a call or field access, or the operand of a cast.
     */
    static boolean replacementNeedsParentheses(Cursor cursor) {
        Object tree = cursor.getValue();
        Object parent = cursor.getParentTreeCursor().getValue();
        return parent instanceof J.Unary || parent instanceof J.Binary || parent instanceof J.InstanceOf ||
               parent instanceof J.TypeCast || parent instanceof J.Ternary ternary && ternary.getCondition() == tree ||
               parent instanceof J.MethodInvocation invocation && invocation.getSelect() == tree ||
               parent instanceof J.FieldAccess;
    }

    /**
     * The primitive kind of the expression's type, or {@code null} when it is not a primitive.
     */
    static JavaType.@Nullable Primitive primitive(@Nullable JavaType type) {
        return type instanceof JavaType.Primitive primitive ? primitive : null;
    }
}
