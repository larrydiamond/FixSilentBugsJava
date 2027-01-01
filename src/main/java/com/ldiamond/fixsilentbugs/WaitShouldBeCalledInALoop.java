package com.ldiamond.fixsilentbugs;

import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Statement;

import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * A thread can wake from {@code wait()} or {@code Condition.await()} without being notified, and another thread can
 * change the state between the notification and the wake-up. {@code if (!ready) wait();} then carries on as if the
 * condition held, a failure that shows up rarely and only under load.
 */
public class WaitShouldBeCalledInALoop extends Recipe {

    private static final List<MethodMatcher> WAITS = Arrays.asList(
            new MethodMatcher("java.lang.Object wait(..)"),
            new MethodMatcher("java.util.concurrent.locks.Condition await*(..)", true));

    @Override
    public String getDisplayName() {
        return "`wait` and `await` should be called in a loop that checks the condition";
    }

    @Override
    public String getDescription() {
        return "Turns `if (condition) wait();` into `while (condition) wait();`, and the same for `Condition.await`, " +
               "`awaitNanos`, `awaitUntil` and `awaitUninterruptibly`, so that the condition is checked again after a " +
               "spurious wake-up. An `if` that has an `else`, does more than wait, or is already inside a loop is left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2274");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitIf(J.If iff, ExecutionContext ctx) {
                J.If i = (J.If) super.visitIf(iff, ctx);
                if (i.getElsePart() != null || !onlyWaits(i.getThenPart()) || isInLoop(getCursor())) {
                    return i;
                }
                return new J.WhileLoop(i.getId(), i.getPrefix(), i.getMarkers(), i.getIfCondition(),
                        i.getPadding().getThenPart());
            }
        };
    }

    private static boolean onlyWaits(Statement statement) {
        Statement only = statement;
        if (statement instanceof J.Block block) {
            if (block.getStatements().size() != 1) {
                return false;
            }
            only = block.getStatements().get(0);
        }
        return only instanceof J.MethodInvocation call && WAITS.stream().anyMatch(matcher -> matcher.matches(call));
    }

    /*
     * Whether a loop encloses the if within its method or lambda: the loop may already check the condition again.
     */
    private static boolean isInLoop(Cursor cursor) {
        Iterator<Object> path = cursor.getParentOrThrow().getPath();
        while (path.hasNext()) {
            Object value = path.next();
            if (value instanceof J.WhileLoop || value instanceof J.DoWhileLoop || value instanceof J.ForLoop ||
                value instanceof J.ForEachLoop) {
                return true;
            }
            if (value instanceof J.MethodDeclaration || value instanceof J.Lambda || value instanceof J.ClassDeclaration) {
                return false;
            }
        }
        return false;
    }
}
