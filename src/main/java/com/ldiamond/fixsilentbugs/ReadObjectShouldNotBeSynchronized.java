package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Set;

/**
 * {@code readObject} runs on an object that is still being deserialized, which no other thread can see yet, so locking it
 * protects nothing. The {@code synchronized} suggests the class is thread-safe when the lock is never contended.
 */
public class ReadObjectShouldNotBeSynchronized extends Recipe {

    @Override
    public String getDisplayName() {
        return "`readObject` should not be `synchronized`";
    }

    @Override
    public String getDescription() {
        return "Removes `synchronized` from `readObject(ObjectInputStream)` methods, which run before any other thread can see " +
               "the object, so the lock has no effect.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2675");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (m.hasModifier(J.Modifier.Type.Synchronized) && isReadObject(m)) {
                    return MethodModifiers.remove(m, J.Modifier.Type.Synchronized);
                }
                return m;
            }
        };
    }

    private static boolean isReadObject(J.MethodDeclaration method) {
        if (!"readObject".equals(method.getSimpleName()) || method.getParameters().size() != 1 ||
            !(method.getParameters().get(0) instanceof J.VariableDeclarations parameter)) {
            return false;
        }
        return TypeUtils.isOfClassType(parameter.getType(), "java.io.ObjectInputStream");
    }
}
