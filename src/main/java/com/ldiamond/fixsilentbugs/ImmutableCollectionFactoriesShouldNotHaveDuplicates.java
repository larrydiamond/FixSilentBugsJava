package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * {@code Set.of} and {@code Map.of} throw {@code IllegalArgumentException} for a duplicate element or key. The call is
 * often in a static field initializer, so the class then fails to load with an {@code ExceptionInInitializerError}
 * far from the typo that caused it.
 */
public class ImmutableCollectionFactoriesShouldNotHaveDuplicates extends Recipe {

    private static final MethodMatcher SET_OF = new MethodMatcher("java.util.Set of(..)");
    private static final MethodMatcher MAP_OF = new MethodMatcher("java.util.Map of(..)");

    @Override
    public String getDisplayName() {
        return "`Set.of` and `Map.of` should not be given duplicates";
    }

    @Override
    public String getDescription() {
        return "Removes repeated elements from `Set.of(..)`, and repeated key-value pairs from `Map.of(..)`, which throw " +
               "`IllegalArgumentException` at runtime. Only literals, variables and fields count as duplicates, since they have " +
               "the same value each time. A `Map.of` key repeated with a different value is left alone, because which value " +
               "was meant is not known.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9361");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                List<Expression> arguments = m.getArguments();
                if (SET_OF.matches(m) && !isVarargsArray(m)) {
                    return withArguments(m, withoutDuplicates(arguments, 1));
                }
                if (MAP_OF.matches(m) && arguments.size() % 2 == 0 && !(arguments.get(0) instanceof J.Empty)) {
                    return withArguments(m, withoutDuplicates(arguments, 2));
                }
                return m;
            }
        };
    }

    /*
     * Set.of(E...) called with an array passes the array's elements, which are not visible here.
     */
    private static boolean isVarargsArray(J.MethodInvocation method) {
        List<Expression> arguments = method.getArguments();
        return arguments.size() == 1 && arguments.get(0).getType() instanceof JavaType.Array;
    }

    /*
     * Also points the call at the overload that takes the new number of arguments, such as Set.of(E, E) after Set.of(E, E, E):
     * its parameters are the first ones of the old overload.
     */
    private static J.MethodInvocation withArguments(J.MethodInvocation method, List<Expression> arguments) {
        if (arguments.size() == method.getArguments().size()) {
            return method;
        }
        J.MethodInvocation m = method.withArguments(arguments);
        JavaType.Method type = m.getMethodType();
        if (type != null && type.getParameterTypes().size() == method.getArguments().size()) {
            int count = arguments.size();
            type = type.withParameterTypes(type.getParameterTypes().subList(0, count))
                    .withParameterNames(type.getParameterNames().subList(0, count));
            m = m.withMethodType(type).withName(m.getName().withType(type));
        }
        return m;
    }

    /**
     * Keeps the first of each group of {@code size} arguments (one element, or a key and its value) that repeats an earlier
     * group exactly.
     */
    private static List<Expression> withoutDuplicates(List<Expression> arguments, int size) {
        List<Expression> kept = new ArrayList<>(arguments.size());
        for (int i = 0; i + size <= arguments.size(); i += size) {
            if (!repeatsEarlierGroup(arguments, i, size)) {
                for (int j = i; j < i + size; j++) {
                    kept.add(arguments.get(j));
                }
            }
        }
        return kept;
    }

    private static boolean repeatsEarlierGroup(List<Expression> arguments, int start, int size) {
        for (int earlier = 0; earlier < start; earlier += size) {
            boolean same = true;
            for (int k = 0; k < size && same; k++) {
                Expression a = arguments.get(earlier + k);
                Expression b = arguments.get(start + k);
                same = hasStableValue(a) && hasStableValue(b) && SemanticallyEqual.areEqual(a, b);
            }
            if (same) {
                return true;
            }
        }
        return false;
    }

    /*
     * Expressions that read the same value every time they are evaluated within one argument list.
     */
    private static boolean hasStableValue(Expression expression) {
        if (expression instanceof J.Literal) {
            return true;
        }
        if (expression instanceof J.Identifier identifier) {
            return identifier.getFieldType() != null;
        }
        if (expression instanceof J.FieldAccess fieldAccess) {
            return fieldAccess.getName().getFieldType() != null &&
                   (fieldAccess.getTarget() instanceof J.Identifier || fieldAccess.getTarget() instanceof J.FieldAccess) &&
                   hasStableTarget(fieldAccess.getTarget());
        }
        return false;
    }

    private static boolean hasStableTarget(Expression target) {
        if (target instanceof J.Identifier) {
            return true;
        }
        return target instanceof J.FieldAccess fieldAccess && hasStableTarget(fieldAccess.getTarget());
    }
}
