package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Optional;
import java.util.Set;

/**
 * {@code synchronized} is not inherited. When a subclass overrides a synchronized method without it, callers that rely on
 * the superclass's locking, such as code that iterates while holding the same lock, race with the override.
 */
public class OverridesOfSynchronizedMethodsShouldBeSynchronized extends Recipe {

    @Override
    public String getDisplayName() {
        return "Overrides of `synchronized` methods should be `synchronized`";
    }

    @Override
    public String getDescription() {
        return "Adds `synchronized` to an instance method that overrides a `synchronized` method of a superclass, so that the " +
               "override takes the same lock that callers of the superclass expect.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3551");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                JavaType.Method type = m.getMethodType();
                if (type == null || m.getBody() == null || m.hasModifier(J.Modifier.Type.Synchronized) ||
                    m.hasModifier(J.Modifier.Type.Static)) {
                    return m;
                }
                Optional<JavaType.Method> overridden = TypeUtils.findOverriddenMethod(type);
                if (overridden.isPresent() && overridden.get().hasFlags(Flag.Synchronized)) {
                    return MethodModifiers.add(m, J.Modifier.Type.Synchronized);
                }
                return m;
            }
        };
    }
}
