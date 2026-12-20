package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Set;

/**
 * Fixes ArchitectureUnitTests rule {@code METHODS_WITH_THE_ASYNC_ANNOTATION_MUST_BE_PUBLIC}.
 */
public class AsyncMethodsMustBePublic extends Recipe {

    static final String ASYNC = "org.springframework.scheduling.annotation.Async";

    @Override
    public String getDisplayName() {
        return "`@Async` methods must be public";
    }

    @Override
    public String getDescription() {
        return "Spring runs `@Async` methods asynchronously through a proxy. A method that is not public bypasses the proxy " +
               "and silently runs synchronously on the caller's thread. Makes `@Async` methods public. " +
               "Fixes ArchitectureUnitTests rule `METHODS_WITH_THE_ASYNC_ANNOTATION_MUST_BE_PUBLIC`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("METHODS_WITH_THE_ASYNC_ANNOTATION_MUST_BE_PUBLIC");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(ASYNC, false), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (!m.hasModifier(J.Modifier.Type.Public) && !isInInterface()
                    && MethodModifiers.hasAnyAnnotation(m, Collections.singleton(ASYNC))) {
                    m = MethodModifiers.setAccess(m, J.Modifier.Type.Public);
                }
                return m;
            }

            private boolean isInInterface() {
                J.ClassDeclaration owner = getCursor().firstEnclosing(J.ClassDeclaration.class);
                return owner != null && owner.getKind() == J.ClassDeclaration.Kind.Type.Interface;
            }
        });
    }
}
