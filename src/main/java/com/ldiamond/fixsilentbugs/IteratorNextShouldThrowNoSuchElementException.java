package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Callers of {@code Iterator.next()} rely on a {@code NoSuchElementException} when there is nothing left: that is how
 * loops written against the interface, and library code such as {@code Iterators} helpers, find the end. A {@code next()}
 * that returns {@code null} or a stale element instead hands the caller a value that was never there.
 */
public class IteratorNextShouldThrowNoSuchElementException extends Recipe {

    private static final String NO_SUCH_ELEMENT = "java.util.NoSuchElementException";

    /*
     * Methods that throw NoSuchElementException themselves when they run out, so that a next() calling one already
     * throws it.
     */
    private static final Set<String> THROWING_METHODS = new HashSet<>(Arrays.asList("next", "nextElement", "previous",
            "element", "getFirst", "getLast", "firstElement", "lastElement", "first", "last", "pop", "remove", "removeFirst",
            "removeLast", "orElseThrow"));

    @Override
    public String getDisplayName() {
        return "`Iterator.next()` should throw `NoSuchElementException` when there are no more elements";
    }

    @Override
    public String getDescription() {
        return "Makes `next()` in an `Iterator` implementation start by throwing a `NoSuchElementException` when `hasNext()` is " +
               "`false`, replacing an `if (!hasNext())` guard that returns a value instead. A `next()` that already throws " +
               "the exception, or calls a method such as another iterator's `next()` that does, is left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2272");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (!isIteratorNext(m) || m.getBody() == null || onlyThrows(m.getBody()) || alreadyThrows(m)) {
                    return m;
                }
                maybeAddImport(NO_SUCH_ELEMENT);
                JavaTemplate guard = JavaTemplate.builder("if (!hasNext()) {\n    throw new NoSuchElementException();\n}")
                        .contextSensitive()
                        .imports(NO_SUCH_ELEMENT)
                        .build();
                Statement first = m.getBody().getStatements().isEmpty() ? null : m.getBody().getStatements().get(0);
                if (first instanceof J.If check && check.getElsePart() == null && isNoNextElementCheck(check.getIfCondition().getTree())) {
                    return guard.apply(updateCursor(m), check.getCoordinates().replace());
                }
                return guard.apply(updateCursor(m), m.getBody().getCoordinates().firstStatement());
            }
        };
    }

    private static boolean isIteratorNext(J.MethodDeclaration method) {
        JavaType.Method type = method.getMethodType();
        return type != null && "next".equals(method.getSimpleName()) && type.getParameterTypes().isEmpty() &&
               !method.hasModifier(J.Modifier.Type.Static) && !method.hasModifier(J.Modifier.Type.Abstract) &&
               TypeUtils.isAssignableTo("java.util.Iterator", type.getDeclaringType());
    }

    /*
     * A next() that does nothing but throw, such as one that is not supported: it never returns an element.
     */
    private static boolean onlyThrows(J.Block body) {
        return body.getStatements().size() == 1 && body.getStatements().get(0) instanceof J.Throw;
    }

    private static boolean isNoNextElementCheck(Expression condition) {
        return Expressions.unwrap(condition) instanceof J.Unary not && not.getOperator() == J.Unary.Type.Not &&
               Expressions.unwrap(not.getExpression()) instanceof J.MethodInvocation call &&
               "hasNext".equals(call.getSimpleName()) && call.getArguments().stream().allMatch(J.Empty.class::isInstance) &&
               (call.getSelect() == null || call.getSelect() instanceof J.Identifier self && "this".equals(self.getSimpleName()));
    }

    private static boolean alreadyThrows(J.MethodDeclaration method) {
        AtomicBoolean throwsAlready = new AtomicBoolean();
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, AtomicBoolean found) {
                if (TypeUtils.isAssignableTo(NO_SUCH_ELEMENT, newClass.getType())) {
                    found.set(true);
                }
                return super.visitNewClass(newClass, found);
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation, AtomicBoolean found) {
                if (THROWING_METHODS.contains(invocation.getSimpleName()) ||
                    "get".equals(invocation.getSimpleName()) && invocation.getSelect() != null &&
                    TypeUtils.isOfClassType(invocation.getSelect().getType(), "java.util.Optional")) {
                    found.set(true);
                }
                return super.visitMethodInvocation(invocation, found);
            }
        }.visit(method.getBody(), throwsAlready);
        return throwsAlready.get();
    }
}
