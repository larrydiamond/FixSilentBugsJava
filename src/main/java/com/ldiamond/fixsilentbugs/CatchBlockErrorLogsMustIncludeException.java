package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Reimplements the transtator rule {@code ExceptionLogging}.
 * <p>
 * {@code log.error("Payment failed")} in a catch block records that something went wrong but throws away the exception, so the
 * log has no stack trace and no cause, and the failure cannot be diagnosed. SLF4J and Log4j 2 both treat a {@code Throwable}
 * passed as the last argument as the exception to log, after filling any {@code {}} placeholders, so appending the caught
 * exception keeps the message and adds the stack trace.
 */
public class CatchBlockErrorLogsMustIncludeException extends Recipe {

    private static final MethodMatcher SLF4J_ERROR = new MethodMatcher("org.slf4j.Logger error(..)");
    private static final MethodMatcher LOG4J_ERROR = new MethodMatcher("org.apache.logging.log4j.Logger error(..)");

    @Override
    public String getDisplayName() {
        return "Error logs in a catch block must include the exception";
    }

    @Override
    public String getDescription() {
        return "An SLF4J or Log4j 2 `error(..)` call in a catch block that does not pass the caught exception loses its stack trace " +
               "and cause. Appends the caught exception as the last argument, which both libraries log as the exception. " +
               "Calls that already pass a `Throwable` are left alone. Reimplements the transtator rule `ExceptionLogging`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("logging");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(SLF4J_ERROR), new UsesMethod<>(LOG4J_ERROR)), new JavaIsoVisitor<>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (!SLF4J_ERROR.matches(m) && !LOG4J_ERROR.matches(m)) {
                    return m;
                }
                J.VariableDeclarations.NamedVariable caught = caughtException(getCursor());
                if (caught == null || passesThrowable(m.getArguments())) {
                    return m;
                }
                J.Identifier exception = new J.Identifier(Tree.randomId(), Space.SINGLE_SPACE, Markers.EMPTY, Collections.emptyList(),
                        caught.getSimpleName(), caught.getType(), caught.getVariableType());
                List<Expression> arguments = m.getArguments();
                if (arguments.size() == 1 && arguments.get(0) instanceof J.Empty) {
                    return m.withArguments(Collections.singletonList(exception.withPrefix(Space.EMPTY)));
                }
                return m.withArguments(ListUtils.concat(arguments, exception));
            }
        });
    }

    private static boolean passesThrowable(List<Expression> arguments) {
        for (Expression argument : arguments) {
            if (TypeUtils.isAssignableTo("java.lang.Throwable", argument.getType())) {
                return true;
            }
        }
        return false;
    }

    /*
     * The exception of the catch block the call sits in directly: not one reached through a lambda, a class or a method declared
     * inside the catch block, where the exception may no longer be what went wrong.
     */
    private static J.VariableDeclarations.@Nullable NamedVariable caughtException(Cursor cursor) {
        for (Cursor c = cursor.getParentTreeCursor(); !(c.getValue() instanceof J.CompilationUnit); c = c.getParentTreeCursor()) {
            Object value = c.getValue();
            if (value instanceof J.Try.Catch catchClause) {
                List<J.VariableDeclarations.NamedVariable> variables = catchClause.getParameter().getTree().getVariables();
                return variables.size() == 1 ? variables.get(0) : null;
            }
            if (value instanceof J.Lambda || value instanceof J.ClassDeclaration || value instanceof J.MethodDeclaration ||
                value instanceof J.NewClass newClass && newClass.getBody() != null) {
                return null;
            }
        }
        return null;
    }
}
