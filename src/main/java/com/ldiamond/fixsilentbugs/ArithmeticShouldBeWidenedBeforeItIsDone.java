package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.marker.Markers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.openrewrite.Tree.randomId;

/**
 * {@code long millisInYear = 1000 * 3600 * 24 * 365} multiplies {@code int}s, overflows, and only then widens the wrong
 * answer to {@code long}. {@code double half = count / 2} divides {@code int}s and drops the fraction before the result
 * becomes a {@code double}. The declared type says what the author wanted; the arithmetic never gets there.
 */
public class ArithmeticShouldBeWidenedBeforeItIsDone extends Recipe {

    private static final Set<J.Binary.Type> OVERFLOWING = EnumSet.of(J.Binary.Type.Addition, J.Binary.Type.Subtraction,
            J.Binary.Type.Multiplication);
    private static final Set<J.Binary.Type> FLOATING = EnumSet.of(J.Binary.Type.Addition, J.Binary.Type.Subtraction,
            J.Binary.Type.Multiplication, J.Binary.Type.Division);

    @Override
    public String getDisplayName() {
        return "Arithmetic should be done in the type it is assigned to";
    }

    @Override
    public String getDescription() {
        return "When `int` arithmetic is assigned, returned or passed as a `long`, or `int` or `long` arithmetic as a `float` or " +
               "`double`, widens the first operand so that the arithmetic is done in the wider type: `1000 * 3600 * 24 * 365` " +
               "becomes `1000L * 3600 * 24 * 365`, and `count / 2` becomes `(double) count / 2`. Only `+`, `-`, `*` and `/` " +
               "chains are changed, and `int` constants that fit in an `int` are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2184");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable,
                                                                      ExecutionContext ctx) {
                J.VariableDeclarations.NamedVariable v = super.visitVariable(variable, ctx);
                if (v.getInitializer() == null || v.getVariableType() == null) {
                    return v;
                }
                return v.withInitializer(widen(v.getInitializer(), v.getVariableType().getType()));
            }

            @Override
            public J.Assignment visitAssignment(J.Assignment assignment, ExecutionContext ctx) {
                J.Assignment a = super.visitAssignment(assignment, ctx);
                return a.withAssignment(widen(a.getAssignment(), a.getVariable().getType()));
            }

            @Override
            public J.Return visitReturn(J.Return aReturn, ExecutionContext ctx) {
                J.Return r = super.visitReturn(aReturn, ctx);
                J.MethodDeclaration method = Enclosing.method(getCursor());
                if (r.getExpression() == null || method == null || method.getMethodType() == null) {
                    return r;
                }
                return r.withExpression(widen(r.getExpression(), method.getMethodType().getReturnType()));
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                return m.withArguments(widenArguments(m.getArguments(), m.getMethodType()));
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass n = super.visitNewClass(newClass, ctx);
                return n.withArguments(widenArguments(n.getArguments(), n.getConstructorType()));
            }
        };
    }

    private static List<Expression> widenArguments(List<Expression> arguments, JavaType.@Nullable Method method) {
        if (method == null || method.hasFlags(Flag.Varargs)) {
            return arguments;
        }
        List<JavaType> parameters = method.getParameterTypes();
        if (parameters.size() != arguments.size()) {
            return arguments;
        }
        List<Expression> widened = new ArrayList<>(arguments);
        boolean changed = false;
        for (int i = 0; i < arguments.size(); i++) {
            widened.set(i, widen(arguments.get(i), parameters.get(i)));
            changed |= widened.get(i) != arguments.get(i);
        }
        return changed ? widened : arguments;
    }

    /*
     * The expression with its first operand widened to the target type, or the expression itself when it is not int or long
     * arithmetic that loses something on the way to the target.
     */
    private static Expression widen(Expression expression, @Nullable JavaType target) {
        JavaType.Primitive to = Expressions.primitive(target);
        if (to != JavaType.Primitive.Long && to != JavaType.Primitive.Float && to != JavaType.Primitive.Double) {
            return expression;
        }
        if (expression instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
            Expression widened = widen(inside, target);
            return widened == inside ? expression : new J.Parentheses<>(parentheses.getId(), parentheses.getPrefix(),
                    parentheses.getMarkers(), JRightPadded.build(widened).withAfter(parentheses.getPadding().getTree().getAfter()));
        }
        if (!(expression instanceof J.Binary binary) || !losesPrecision(binary, to)) {
            return expression;
        }
        return widenFirstOperand(binary, to);
    }

    private static boolean losesPrecision(J.Binary binary, JavaType.Primitive to) {
        JavaType.Primitive type = Expressions.primitive(binary.getType());
        boolean narrower = to == JavaType.Primitive.Long ? type == JavaType.Primitive.Int
                                                         : type == JavaType.Primitive.Int || type == JavaType.Primitive.Long;
        if (!narrower || !isChain(binary, to == JavaType.Primitive.Long ? OVERFLOWING : FLOATING)) {
            return false;
        }
        return hasDivision(binary) || !fitsInInt(binary);
    }

    /*
     * A chain such as a * b + c - d, evaluated left to right, whose right operands are not arithmetic themselves: widening
     * the first operand then widens every step.
     */
    private static boolean isChain(Expression expression, Set<J.Binary.Type> operators) {
        if (!(expression instanceof J.Binary binary)) {
            return true;
        }
        return operators.contains(binary.getOperator()) && !(Expressions.unwrap(binary.getRight()) instanceof J.Binary) &&
               isChain(binary.getLeft(), operators);
    }

    private static boolean hasDivision(Expression expression) {
        return expression instanceof J.Binary binary &&
               (binary.getOperator() == J.Binary.Type.Division || hasDivision(binary.getLeft()));
    }

    /*
     * Whether the chain is made of int literals only and its exact value fits in an int, as in 60 * 1000: nothing is lost.
     */
    private static boolean fitsInInt(Expression expression) {
        Long value = exactValue(expression);
        return value != null && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE;
    }

    private static @Nullable Long exactValue(Expression expression) {
        Expression e = Expressions.unwrap(expression);
        if (e instanceof J.Literal literal) {
            return literal.getValue() instanceof Integer value ? Long.valueOf(value) : null;
        }
        if (!(e instanceof J.Binary binary)) {
            return null;
        }
        Long left = exactValue(binary.getLeft());
        Long right = exactValue(binary.getRight());
        if (left == null || right == null) {
            return null;
        }
        try {
            return switch (binary.getOperator()) {
                case Addition -> Math.addExact(left, right);
                case Subtraction -> Math.subtractExact(left, right);
                default -> Math.multiplyExact(left, right);
            };
        } catch (ArithmeticException overflow) {
            return null;
        }
    }

    private static J.Binary widenFirstOperand(J.Binary binary, JavaType.Primitive to) {
        Expression left = binary.getLeft();
        Expression widened = left instanceof J.Binary inner ? widenFirstOperand(inner, to) : widenOperand(left, to);
        return binary.withLeft(widened).withType(to);
    }

    private static Expression widenOperand(Expression operand, JavaType.Primitive to) {
        if (operand instanceof J.Literal literal && literal.getValue() instanceof Integer && literal.getValueSource() != null &&
            isDecimal(literal.getValueSource())) {
            String source = literal.getValueSource();
            return switch (to) {
                case Long -> literal.withValueSource(source + "L").withValue(((Integer) literal.getValue()).longValue()).withType(to);
                case Float -> literal.withValueSource(source + "F").withValue(((Integer) literal.getValue()).floatValue()).withType(to);
                default -> literal.withValueSource(source + ".0").withValue(((Integer) literal.getValue()).doubleValue()).withType(to);
            };
        }
        return new J.TypeCast(randomId(), operand.getPrefix(), Markers.EMPTY,
                new J.ControlParentheses<TypeTree>(randomId(), Space.EMPTY, Markers.EMPTY,
                        JRightPadded.build(new J.Primitive(randomId(), Space.EMPTY, Markers.EMPTY, to))),
                operand.withPrefix(Space.SINGLE_SPACE));
    }

    private static boolean isDecimal(String source) {
        return !source.isEmpty() && source.chars().allMatch(c -> Character.isDigit(c) || c == '_') &&
               (source.length() == 1 || source.charAt(0) != '0');
    }
}
