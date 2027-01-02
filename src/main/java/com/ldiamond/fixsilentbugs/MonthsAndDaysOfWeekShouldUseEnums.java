package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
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

import java.time.DayOfWeek;
import java.time.Month;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * {@code LocalDate.of(2024, 1, 15)} and {@code date.getMonthValue() == 9} make the reader translate numbers into months,
 * and {@code day.getValue() == 6} leaves them to remember whether the week starts on Sunday or Monday. The {@code Month}
 * and {@code DayOfWeek} constants say which one is meant.
 */
public class MonthsAndDaysOfWeekShouldUseEnums extends Recipe {

    private static final String MONTH = "java.time.Month";
    private static final String DAY_OF_WEEK = "java.time.DayOfWeek";

    /*
     * Factory methods with an overload that takes a Month in place of the int month, and the position of the month.
     */
    private static final List<MonthArgument> MONTH_ARGUMENTS = Arrays.asList(
            new MonthArgument(new MethodMatcher("java.time.LocalDate of(int, int, int)"), 1),
            new MonthArgument(new MethodMatcher("java.time.LocalDateTime of(int, int, int, int, int)"), 1),
            new MonthArgument(new MethodMatcher("java.time.LocalDateTime of(int, int, int, int, int, int)"), 1),
            new MonthArgument(new MethodMatcher("java.time.LocalDateTime of(int, int, int, int, int, int, int)"), 1),
            new MonthArgument(new MethodMatcher("java.time.YearMonth of(int, int)"), 1),
            new MonthArgument(new MethodMatcher("java.time.MonthDay of(int, int)"), 0));

    private static final MethodMatcher MONTH_OF = new MethodMatcher("java.time.Month of(int)");
    private static final MethodMatcher DAY_OF_WEEK_OF = new MethodMatcher("java.time.DayOfWeek of(int)");
    private static final MethodMatcher GET_MONTH_VALUE = new MethodMatcher("java.time.temporal.TemporalAccessor getMonthValue()", true);
    private static final MethodMatcher MONTH_GET_VALUE = new MethodMatcher("java.time.Month getValue()");
    private static final MethodMatcher DAY_OF_WEEK_GET_VALUE = new MethodMatcher("java.time.DayOfWeek getValue()");

    private record MonthArgument(MethodMatcher method, int position) {
    }

    @Override
    public String getDisplayName() {
        return "Months and days of the week should be named with `Month` and `DayOfWeek`, not numbers";
    }

    @Override
    public String getDescription() {
        return "Replaces month numbers with `Month` constants in `LocalDate.of`, `LocalDateTime.of`, `YearMonth.of`, " +
               "`MonthDay.of` and `Month.of`, comparisons of `getMonthValue()` with a number with comparisons of `getMonth()` " +
               "with a `Month`, and day numbers in `DayOfWeek.of` and comparisons of `DayOfWeek.getValue()` with " +
               "`DayOfWeek` constants. Only literal numbers in the valid range are changed.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S8694");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitLiteral(J.Literal literal, ExecutionContext ctx) {
                J.Literal l = (J.Literal) super.visitLiteral(literal, ctx);
                if (!(getCursor().getParentTreeCursor().getValue() instanceof J.MethodInvocation call)) {
                    return l;
                }
                int position = call.getArguments().indexOf(literal);
                boolean monthArgument = MONTH_ARGUMENTS.stream()
                        .anyMatch(argument -> argument.method().matches(call) && argument.position() == position);
                String constant = monthArgument ? monthName(l) : null;
                return constant == null ? l : imported(constant(MONTH, constant, getCursor(), l));
            }

            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J visited = super.visitMethodInvocation(method, ctx);
                if (!(visited instanceof J.MethodInvocation m)) {
                    return visited;
                }
                String month = MONTH_OF.matches(m) ? monthName(m.getArguments().get(0)) : null;
                if (month != null) {
                    return imported(constant(MONTH, month, getCursor(), m));
                }
                String day = DAY_OF_WEEK_OF.matches(m) ? dayName(m.getArguments().get(0)) : null;
                if (day != null) {
                    return imported(constant(DAY_OF_WEEK, day, getCursor(), m));
                }
                return withMonthParameterTypes(m);
            }

            @Override
            public J visitBinary(J.Binary binary, ExecutionContext ctx) {
                J.Binary b = (J.Binary) super.visitBinary(binary, ctx);
                if (b.getOperator() != J.Binary.Type.Equal && b.getOperator() != J.Binary.Type.NotEqual) {
                    return b;
                }
                J replaced = compareEnum(b, b.getLeft(), b.getRight(), getCursor());
                if (replaced == b) {
                    replaced = compareEnum(b, b.getRight(), b.getLeft(), getCursor());
                }
                return replaced == b ? b : imported(replaced);
            }

            /*
             * Imports whichever of Month and DayOfWeek the changed code now names; maybeAddImport skips a type that is
             * not used.
             */
            private J imported(J changed) {
                maybeAddImport(MONTH);
                maybeAddImport(DAY_OF_WEEK);
                return changed;
            }
        };
    }

    /*
     * For value.getMonthValue() == 9, month.getValue() == 9 or day.getValue() == 6: the comparison of the value's enum
     * with the constant. Otherwise the comparison itself.
     */
    private static J compareEnum(J.Binary comparison, Expression call, Expression number, Cursor cursor) {
        if (!(Expressions.unwrap(call) instanceof J.MethodInvocation getter) || getter.getSelect() == null) {
            return comparison;
        }
        String operator = comparison.getOperator() == J.Binary.Type.Equal ? " == " : " != ";
        Expression select = getter.getSelect();
        JavaType.FullyQualified selectType = TypeUtils.asFullyQualified(select.getType());
        String month = monthName(number);
        String day = dayName(number);
        String code;
        if (GET_MONTH_VALUE.matches(getter) && selectType != null && month != null) {
            code = placeholder(selectType.getFullyQualifiedName()) + ".getMonth()" + operator + "Month." + month;
        } else if (MONTH_GET_VALUE.matches(getter) && month != null) {
            code = placeholder(MONTH) + operator + "Month." + month;
        } else if (DAY_OF_WEEK_GET_VALUE.matches(getter) && day != null) {
            code = placeholder(DAY_OF_WEEK) + operator + "DayOfWeek." + day;
        } else {
            return comparison;
        }
        return JavaTemplate.builder(code)
                .imports(MONTH, DAY_OF_WEEK)
                .build()
                .apply(cursor, comparison.getCoordinates().replace(), select);
    }

    /*
     * A template placeholder for an expression of the type.
     */
    private static String placeholder(String type) {
        return "#{any(" + type + ")}";
    }

    private static J constant(String enumType, String constant, Cursor cursor, Expression replaced) {
        String simpleName = enumType.substring(enumType.lastIndexOf('.') + 1);
        return JavaTemplate.builder(simpleName + "." + constant)
                .imports(enumType)
                .build()
                .apply(cursor, replaced.getCoordinates().replace());
    }

    /*
     * After a month number became a Month constant, the call is to the overload that takes a Month.
     */
    private static J.MethodInvocation withMonthParameterTypes(J.MethodInvocation call) {
        JavaType.Method type = call.getMethodType();
        if (type == null || MONTH_ARGUMENTS.stream().noneMatch(argument -> argument.method().matches(call))) {
            return call;
        }
        List<JavaType> parameters = new ArrayList<>(type.getParameterTypes());
        boolean changed = false;
        for (int i = 0; i < call.getArguments().size() && i < parameters.size(); i++) {
            JavaType argumentType = call.getArguments().get(i).getType();
            if (TypeUtils.isOfClassType(argumentType, MONTH) && parameters.get(i) != argumentType) {
                parameters.set(i, argumentType);
                changed = true;
            }
        }
        return changed ? call.withMethodType(type.withParameterTypes(parameters)) : call;
    }

    private static @Nullable String monthName(Expression expression) {
        Integer number = smallInteger(expression);
        return number != null && number >= 1 && number <= 12 ? Month.of(number).name() : null;
    }

    private static @Nullable String dayName(Expression expression) {
        Integer number = smallInteger(expression);
        return number != null && number >= 1 && number <= 7 ? DayOfWeek.of(number).name() : null;
    }

    private static @Nullable Integer smallInteger(Expression expression) {
        return Expressions.unwrap(expression) instanceof J.Literal literal && literal.getValue() instanceof Integer value ?
                value : null;
    }
}
