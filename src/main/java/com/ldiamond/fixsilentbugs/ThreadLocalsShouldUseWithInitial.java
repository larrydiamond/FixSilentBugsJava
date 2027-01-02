package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * An anonymous {@code ThreadLocal} subclass that only overrides {@code initialValue()} is a class, a file in the build
 * output and several lines of code for what {@code ThreadLocal.withInitial(() -> value)} says in one.
 */
public class ThreadLocalsShouldUseWithInitial extends Recipe {

    private static final String THREAD_LOCAL = "java.lang.ThreadLocal";

    @Override
    public String getDisplayName() {
        return "`ThreadLocal.withInitial` should be used instead of overriding `initialValue`";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S4065");
    }

    @Override
    public String getDescription() {
        return "Replaces an anonymous `ThreadLocal` subclass whose only member is an `initialValue()` method returning one " +
               "expression with `ThreadLocal.withInitial(() -> expression)`, where it is assigned, initializes a variable or " +
               "is returned. Bodies that use `this`, `super` or other methods of the `ThreadLocal`, or have comments, are " +
               "left alone.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass n = (J.NewClass) super.visitNewClass(newClass, ctx);
                Expression initialValue = initialValue(n);
                if (initialValue == null || !isTargetTyped(n, getCursor())) {
                    return n;
                }
                return JavaTemplate.builder("ThreadLocal.withInitial(() -> #{any()})")
                        .build()
                        .apply(getCursor(), n.getCoordinates().replace(), initialValue);
            }
        };
    }

    /*
     * The expression the anonymous subclass's initialValue() returns, when that method is all there is to it.
     */
    private static @Nullable Expression initialValue(J.NewClass newClass) {
        if (newClass.getBody() == null || newClass.getClazz() == null ||
            !TypeUtils.isOfClassType(newClass.getClazz().getType(), THREAD_LOCAL) ||
            newClass.getArguments().stream().anyMatch(argument -> !(argument instanceof J.Empty)) ||
            newClass.getBody().getStatements().size() != 1 || !newClass.getBody().getEnd().getComments().isEmpty() ||
            !(newClass.getBody().getStatements().get(0) instanceof J.MethodDeclaration method) ||
            !"initialValue".equals(method.getSimpleName()) || !method.getParameters().stream().allMatch(J.Empty.class::isInstance) ||
            method.getBody() == null || method.getBody().getStatements().size() != 1 ||
            !method.getBody().getEnd().getComments().isEmpty() ||
            !(method.getBody().getStatements().get(0) instanceof J.Return aReturn) || aReturn.getExpression() == null ||
            !aReturn.getComments().isEmpty() || usesTheThreadLocal(aReturn)) {
            return null;
        }
        return aReturn.getExpression();
    }

    private static boolean usesTheThreadLocal(Statement statement) {
        AtomicBoolean uses = new AtomicBoolean();
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, AtomicBoolean found) {
                if ("this".equals(identifier.getSimpleName()) || "super".equals(identifier.getSimpleName())) {
                    found.set(true);
                }
                return super.visitIdentifier(identifier, found);
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                JavaType.Method type = method.getMethodType();
                if (method.getSelect() == null &&
                    (type == null || TypeUtils.isAssignableTo(THREAD_LOCAL, type.getDeclaringType()))) {
                    found.set(true);
                }
                return super.visitMethodInvocation(method, found);
            }
        }.visit(statement, uses);
        return uses.get();
    }

    /*
     * Whether the new ThreadLocal goes straight into a variable, field or return value declared as a ThreadLocal, whose type
     * tells withInitial what kind of ThreadLocal to make. A var declaration would take the anonymous class's type instead.
     */
    private static boolean isTargetTyped(J.NewClass newClass, Cursor cursor) {
        Object parent = cursor.getParentTreeCursor().getValue();
        JavaType target = null;
        if (parent instanceof J.VariableDeclarations.NamedVariable variable && variable.getInitializer() == newClass &&
            variable.getVariableType() != null) {
            target = variable.getVariableType().getType();
        } else if (parent instanceof J.Assignment assignment && assignment.getAssignment() == newClass) {
            target = assignment.getVariable().getType();
        } else if (parent instanceof J.Return) {
            J.MethodDeclaration method = Enclosing.method(cursor.getParentTreeCursor());
            target = method == null || method.getMethodType() == null ? null : method.getMethodType().getReturnType();
        }
        return TypeUtils.isOfClassType(target, THREAD_LOCAL);
    }
}
