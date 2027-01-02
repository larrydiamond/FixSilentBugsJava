package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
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

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code LocalDate.from(ZonedDateTime.now(zone))} builds a full date and time in a zone, then throws away everything but
 * the date, which is exactly what {@code LocalDate.now(zone)} returns. The detour makes the reader check that the two
 * agree on the zone and the clock.
 */
public class CurrentTimesShouldBeCreatedDirectly extends Recipe {

    private static final MethodMatcher INSTANT_NOW = new MethodMatcher("java.time.Instant now()");
    private static final MethodMatcher AT_ZONE = new MethodMatcher("java.time.Instant atZone(java.time.ZoneId)");
    private static final MethodMatcher AT_OFFSET = new MethodMatcher("java.time.Instant atOffset(java.time.ZoneOffset)");

    /*
     * For each java.time type whose now() result is converted: the types that from() can always build from it.
     */
    private static final String JAVA_TIME = "java.time.";
    private static final String CLOCK = JAVA_TIME + "Clock";

    // Simple names of the java.time types that have both now() and from()
    private static final String INSTANT = "Instant";
    private static final String LOCAL_DATE = "LocalDate";
    private static final String LOCAL_DATE_TIME = "LocalDateTime";
    private static final String LOCAL_TIME = "LocalTime";
    private static final String MONTH_DAY = "MonthDay";
    private static final String OFFSET_DATE_TIME = "OffsetDateTime";
    private static final String OFFSET_TIME = "OffsetTime";
    private static final String YEAR = "Year";
    private static final String YEAR_MONTH = "YearMonth";
    private static final String ZONED_DATE_TIME = "ZonedDateTime";

    private static final Map<String, Set<String>> CONVERTIBLE = new HashMap<>();

    static {
        List<String> dateTimeParts = Arrays.asList(LOCAL_DATE, LOCAL_TIME, LOCAL_DATE_TIME, YEAR_MONTH, YEAR, MONTH_DAY);
        Set<String> fromOffset = new HashSet<>(dateTimeParts);
        fromOffset.addAll(Arrays.asList(OFFSET_DATE_TIME, OFFSET_TIME, INSTANT));
        // ZonedDateTime.from(OffsetDateTime.now()) has the offset as its zone, where ZonedDateTime.now() has the region
        Set<String> fromZoned = new HashSet<>(fromOffset);
        fromZoned.add(ZONED_DATE_TIME);
        CONVERTIBLE.put(ZONED_DATE_TIME, fromZoned);
        CONVERTIBLE.put(OFFSET_DATE_TIME, fromOffset);
        CONVERTIBLE.put(LOCAL_DATE_TIME, new HashSet<>(dateTimeParts));
        CONVERTIBLE.put(LOCAL_DATE, new HashSet<>(Arrays.asList(LOCAL_DATE, YEAR_MONTH, YEAR, MONTH_DAY)));
        CONVERTIBLE.put(LOCAL_TIME, Collections.singleton(LOCAL_TIME));
        CONVERTIBLE.put(OFFSET_TIME, new HashSet<>(Arrays.asList(LOCAL_TIME, OFFSET_TIME)));
        CONVERTIBLE.put(YEAR_MONTH, new HashSet<>(Arrays.asList(YEAR_MONTH, YEAR)));
        CONVERTIBLE.put(YEAR, Collections.singleton(YEAR));
        CONVERTIBLE.put(MONTH_DAY, Collections.singleton(MONTH_DAY));
    }

    @Override
    public String getDisplayName() {
        return "The current date or time should be created directly, not converted from another `now()`";
    }

    @Override
    public String getDescription() {
        return "Replaces `LocalDate.from(ZonedDateTime.now(zone))` with `LocalDate.now(zone)`, and the same for the other " +
               "`java.time` types and for `now()` and `now(clock)`, when the converted type always holds what the result " +
               "needs. Also replaces `T.from(Instant.now().atZone(zone))` with `T.now(zone)`. `Instant.now` takes no zone, so " +
               "it is only produced from `now()` and `now(clock)`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S8695");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                String target = javaTimeType(m);
                if (target == null || !"from".equals(m.getSimpleName()) || m.getSelect() == null || m.getArguments().size() != 1 ||
                    !(Expressions.unwrap(m.getArguments().get(0)) instanceof J.MethodInvocation source)) {
                    return m;
                }
                List<Expression> nowArguments = nowArguments(source, target);
                if (nowArguments == null) {
                    return m;
                }
                String select = m.getSelect().printTrimmed(getCursor());
                if (nowArguments.isEmpty()) {
                    return JavaTemplate.builder(select + ".now()")
                            .contextSensitive()
                            .build()
                            .apply(getCursor(), m.getCoordinates().replace());
                }
                Expression argument = nowArguments.get(0);
                String type = TypeUtils.isAssignableTo(CLOCK, argument.getType()) ? CLOCK : "java.time.ZoneId";
                return JavaTemplate.builder(select + ".now(#{any(" + type + ")})")
                        .contextSensitive()
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), argument);
            }
        };
    }

    /*
     * For a now(), now(zone) or now(clock) call, or Instant.now().atZone(zone), that from() on the target can always
     * convert: the arguments to give the target's own now(). Otherwise null.
     */
    private static @Nullable List<Expression> nowArguments(J.MethodInvocation source, String target) {
        if ((AT_ZONE.matches(source) || AT_OFFSET.matches(source)) && source.getSelect() != null &&
            Expressions.unwrap(source.getSelect()) instanceof J.MethodInvocation instant && INSTANT_NOW.matches(instant)) {
            String converted = AT_ZONE.matches(source) ? ZONED_DATE_TIME : OFFSET_DATE_TIME;
            return CONVERTIBLE.get(converted).contains(target) && !INSTANT.equals(target) ? source.getArguments() : null;
        }
        String sourceType = javaTimeType(source);
        if (sourceType == null || !"now".equals(source.getSimpleName()) || !CONVERTIBLE.containsKey(sourceType) ||
            !CONVERTIBLE.get(sourceType).contains(target)) {
            return null;
        }
        List<Expression> arguments = source.getArguments().stream().filter(argument -> !(argument instanceof J.Empty)).toList();
        boolean zoned = arguments.size() == 1 && !TypeUtils.isAssignableTo(CLOCK, arguments.get(0).getType());
        return INSTANT.equals(target) && zoned ? null : arguments;
    }

    /*
     * The simple name of the java.time class that declares the static method, or null.
     */
    private static @Nullable String javaTimeType(J.MethodInvocation method) {
        JavaType.Method type = method.getMethodType();
        if (type == null) {
            return null;
        }
        String declaring = type.getDeclaringType().getFullyQualifiedName();
        return declaring.startsWith(JAVA_TIME) && declaring.indexOf('.', JAVA_TIME.length()) < 0 ?
                declaring.substring(JAVA_TIME.length()) : null;
    }
}
