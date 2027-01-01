package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A {@code ScheduledThreadPoolExecutor} never grows past its core pool size, so with a core size of 0 it keeps no thread
 * to run its tasks, and on JDK 8 it keeps a CPU busy while a delayed task waits (JDK-8129861). The pool was meant to run
 * the tasks, and at least one core thread is what does that.
 */
public class ScheduledThreadPoolsShouldHaveCoreThreads extends Recipe {

    private static final String SCHEDULED_POOL = "java.util.concurrent.ScheduledThreadPoolExecutor";
    private static final MethodMatcher NEW_SCHEDULED_POOL = new MethodMatcher("java.util.concurrent.Executors newScheduledThreadPool(int, ..)");
    private static final MethodMatcher SET_CORE_POOL_SIZE =
            new MethodMatcher("java.util.concurrent.ThreadPoolExecutor setCorePoolSize(int)", true);

    @Override
    public String getDisplayName() {
        return "`ScheduledThreadPoolExecutor` should not have 0 core threads";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2122");
    }

    @Override
    public String getDescription() {
        return "Changes a core pool size of 0 to 1 in `new ScheduledThreadPoolExecutor(0, ..)`, " +
               "`Executors.newScheduledThreadPool(0, ..)` and `setCorePoolSize(0)` on a `ScheduledThreadPoolExecutor`, which " +
               "never grows past its core size and so needs at least one core thread to run its tasks.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass n = super.visitNewClass(newClass, ctx);
                if (!TypeUtils.isOfClassType(n.getType(), SCHEDULED_POOL) || n.getBody() != null) {
                    return n;
                }
                return n.withArguments(atLeastOneCoreThread(n.getArguments()));
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                boolean scheduledCoreSize = SET_CORE_POOL_SIZE.matches(m) && m.getSelect() != null &&
                                            TypeUtils.isAssignableTo(SCHEDULED_POOL, m.getSelect().getType());
                if (!scheduledCoreSize && !NEW_SCHEDULED_POOL.matches(m)) {
                    return m;
                }
                return m.withArguments(atLeastOneCoreThread(m.getArguments()));
            }
        };
    }

    private static List<Expression> atLeastOneCoreThread(List<Expression> arguments) {
        return Objects.requireNonNull(ListUtils.mapFirst(arguments, first ->
                first instanceof J.Literal literal && Integer.valueOf(0).equals(literal.getValue()) ?
                        literal.withValue(1).withValueSource("1").withType(JavaType.Primitive.Int) : first));
    }
}
