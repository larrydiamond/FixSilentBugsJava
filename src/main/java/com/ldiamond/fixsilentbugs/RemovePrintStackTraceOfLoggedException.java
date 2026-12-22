package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reimplements the transtator rule {@code ExcessPrintStackTrace}.
 * <p>
 * Once an exception has been handed to a logger, a following {@code e.printStackTrace()} writes the same stack trace a second
 * time, to standard error, outside the logging configuration: unformatted, without timestamps or request context, and often
 * into a container log nobody reads. OpenRewrite's {@code PrintStackTraceToLogError} turns {@code printStackTrace()} into a
 * logger call, which in this situation would log the exception twice; this recipe removes the duplicate instead.
 */
public class RemovePrintStackTraceOfLoggedException extends Recipe {

    private static final MethodMatcher PRINT_STACK_TRACE = new MethodMatcher("java.lang.Throwable printStackTrace()");

    private static final List<String> LOGGER_TYPES = Arrays.asList(
            "org.slf4j.Logger",
            "org.apache.logging.log4j.Logger",
            "org.apache.commons.logging.Log",
            "java.util.logging.Logger",
            "java.lang.System.Logger");

    @Override
    public String getDisplayName() {
        return "Remove `printStackTrace()` of an exception that is already logged";
    }

    @Override
    public String getDescription() {
        return "Removes `e.printStackTrace()` when the same block passes `e` to an SLF4J, Log4j 2, Commons Logging, " +
               "`java.util.logging` or `System.Logger` call, which already records the stack trace. " +
               "Reimplements the transtator rule `ExcessPrintStackTrace`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("logging");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(PRINT_STACK_TRACE), new JavaIsoVisitor<>() {
            @Override
            public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
                J.Block b = super.visitBlock(block, ctx);
                Set<String> logged = loggedExceptions(b.getStatements());
                if (logged.isEmpty()) {
                    return b;
                }
                return b.withStatements(ListUtils.map(b.getStatements(), statement ->
                        logged.contains(printedException(statement)) ? null : statement));
            }
        });
    }

    /*
     * Names of the variables this block passes to a logger as the last argument, where every logging library takes the exception.
     */
    private static Set<String> loggedExceptions(List<Statement> statements) {
        Set<String> names = new HashSet<>();
        for (Statement statement : statements) {
            if (statement instanceof J.MethodInvocation call && isLoggerCall(call)) {
                List<Expression> arguments = call.getArguments();
                Expression last = arguments.get(arguments.size() - 1);
                if (last instanceof J.Identifier identifier && TypeUtils.isAssignableTo("java.lang.Throwable", identifier.getType())) {
                    names.add(identifier.getSimpleName());
                }
            }
        }
        return names;
    }

    private static boolean isLoggerCall(J.MethodInvocation call) {
        JavaType.Method method = call.getMethodType();
        if (method == null) {
            return false;
        }
        for (String loggerType : LOGGER_TYPES) {
            if (TypeUtils.isAssignableTo(loggerType, method.getDeclaringType())) {
                return true;
            }
        }
        return false;
    }

    /*
     * The name of the variable in a "name.printStackTrace();" statement, or null for any other statement.
     */
    private static @Nullable String printedException(Statement statement) {
        if (statement instanceof J.MethodInvocation call && PRINT_STACK_TRACE.matches(call) &&
            call.getSelect() instanceof J.Identifier identifier) {
            return identifier.getSimpleName();
        }
        return null;
    }
}
