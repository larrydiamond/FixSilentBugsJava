package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * A {@code ScheduledThreadPoolExecutor} always runs with its core pool size: its queue is unbounded, so it never starts
 * the extra threads that {@code setMaximumPoolSize} allows. The call reads as if the pool can grow under load, and it
 * never does.
 */
public class ScheduledThreadPoolMaximumSizeShouldNotBeSet extends Recipe {

    private static final MethodMatcher SET_MAXIMUM_POOL_SIZE =
            new MethodMatcher("java.util.concurrent.ThreadPoolExecutor setMaximumPoolSize(int)", true);

    @Override
    public String getDisplayName() {
        return "`ScheduledThreadPoolExecutor.setMaximumPoolSize` should not be called";
    }

    @Override
    public String getDescription() {
        return "Removes `setMaximumPoolSize(..)` statements on a `ScheduledThreadPoolExecutor`, which always runs with its core " +
               "pool size, so the call has no effect. Set the core pool size to the number of threads the pool needs instead.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9132");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
                J.Block b = super.visitBlock(block, ctx);
                return b.withStatements(Objects.requireNonNull(ListUtils.map(b.getStatements(), statement ->
                        statement instanceof J.MethodInvocation method && isOnScheduledPool(method) ? null : statement)));
            }
        };
    }

    private static boolean isOnScheduledPool(J.MethodInvocation method) {
        return SET_MAXIMUM_POOL_SIZE.matches(method) && method.getSelect() != null &&
               TypeUtils.isAssignableTo("java.util.concurrent.ScheduledThreadPoolExecutor", method.getSelect().getType());
    }
}
