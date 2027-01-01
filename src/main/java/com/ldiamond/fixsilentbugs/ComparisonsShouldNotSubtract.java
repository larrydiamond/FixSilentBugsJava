package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Iterator;
import java.util.Set;

/**
 * {@code return this.value - other.value} sorts correctly until the difference overflows: comparing
 * {@code Integer.MAX_VALUE} with {@code -1} gives a negative result, so the larger value sorts first. With
 * {@code (int) (a - b)} on {@code long}s the cast throws away the high bits, and the sign of the result is anyone's guess.
 */
public class ComparisonsShouldNotSubtract extends Recipe {

    @Override
    public String getDisplayName() {
        return "`compareTo` and `compare` should not subtract the values they compare";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9354");
    }

    @Override
    public String getDescription() {
        return "In `compareTo` and `compare` methods and in `Comparator` lambdas, replaces `return a - b` on `int` values with " +
               "`Integer.compare(a, b)`, and `(int) (a - b)` on `long`, `float` or `double` values with `Long.compare`, " +
               "`Float.compare` or `Double.compare`, which can't overflow or truncate.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitReturn(J.Return aReturn, ExecutionContext ctx) {
                J.Return r = (J.Return) super.visitReturn(aReturn, ctx);
                Expression returned = r.getExpression();
                if (returned == null || !isComparisonResult(getCursor())) {
                    return r;
                }
                Expression compared = compare(returned, new Cursor(getCursor(), returned));
                return compared == returned ? r : r.withExpression(compared);
            }

            @Override
            public J visitLambda(J.Lambda lambda, ExecutionContext ctx) {
                J.Lambda l = (J.Lambda) super.visitLambda(lambda, ctx);
                if (!(l.getBody() instanceof Expression body) || !isComparator(l.getType())) {
                    return l;
                }
                Expression compared = compare(body, new Cursor(getCursor(), body));
                return compared == body ? l : l.withBody(compared);
            }
        };
    }

    /*
     * The comparison that replaces a subtraction, or the expression itself when it is not one this recipe changes.
     */
    private static Expression compare(Expression expression, Cursor cursor) {
        Expression e = Expressions.unwrap(expression);
        String wrapper = null;
        J.Binary difference = null;
        if (e instanceof J.Binary binary && isDifference(binary, JavaType.Primitive.Int)) {
            wrapper = "Integer";
            difference = binary;
        } else if (e instanceof J.TypeCast cast && cast.getClazz().getTree().getType() == JavaType.Primitive.Int &&
                   Expressions.unwrap(cast.getExpression()) instanceof J.Binary binary) {
            wrapper = wrapperOfWideDifference(binary);
            difference = binary;
        }
        if (wrapper == null || difference == null) {
            return expression;
        }
        String type = wrapper.equals("Integer") ? "int" : wrapper.toLowerCase();
        return JavaTemplate.builder(wrapper + ".compare(#{any(" + type + ")}, #{any(" + type + ")})")
                .build()
                .apply(cursor, expression.getCoordinates().replace(), difference.getLeft(), difference.getRight());
    }

    private static @Nullable String wrapperOfWideDifference(J.Binary binary) {
        if (isDifference(binary, JavaType.Primitive.Long)) {
            return "Long";
        }
        if (isDifference(binary, JavaType.Primitive.Float)) {
            return "Float";
        }
        return isDifference(binary, JavaType.Primitive.Double) ? "Double" : null;
    }

    private static boolean isDifference(J.Binary binary, JavaType.Primitive type) {
        return binary.getOperator() == J.Binary.Type.Subtraction && binary.getType() == type &&
               isOperand(binary.getLeft(), type) && isOperand(binary.getRight(), type);
    }

    /*
     * Both operands have the compared type, so that the comparison sees the same values: a difference of two shorts is an
     * int, but can't overflow.
     */
    private static boolean isOperand(Expression operand, JavaType.Primitive type) {
        JavaType operandType = operand.getType();
        return operandType == type || TypeUtils.isOfClassType(operandType, boxed(type));
    }

    private static String boxed(JavaType.Primitive type) {
        return switch (type) {
            case Int -> "java.lang.Integer";
            case Long -> "java.lang.Long";
            case Float -> "java.lang.Float";
            default -> "java.lang.Double";
        };
    }

    /*
     * Whether the return statement returns from a compareTo(T) or compare(T, T) method, or from a Comparator lambda.
     */
    private static boolean isComparisonResult(Cursor cursor) {
        Iterator<Object> path = cursor.getPath();
        while (path.hasNext()) {
            Object value = path.next();
            if (value instanceof J.Lambda lambda) {
                return isComparator(lambda.getType());
            }
            if (value instanceof J.MethodDeclaration method) {
                return Enclosing.isMethod(method, "compareTo", JavaType.Primitive.Int, 1) ||
                       Enclosing.isMethod(method, "compare", JavaType.Primitive.Int, 2);
            }
            if (value instanceof J.ClassDeclaration || value instanceof J.NewClass) {
                return false;
            }
        }
        return false;
    }

    private static boolean isComparator(@Nullable JavaType type) {
        return TypeUtils.isOfClassType(type, "java.util.Comparator");
    }
}
