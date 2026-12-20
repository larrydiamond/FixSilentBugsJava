package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.marker.SearchResult;

import java.util.Collections;
import java.util.Set;

/**
 * Fixes ArchitectureUnitTests rule {@code SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC}.
 */
public class SpringProxiedMethodsMustNotBePrivateFinalOrStatic extends Recipe {

    static final String STATIC_MESSAGE = "Spring proxies cannot intercept static methods, so this annotation is ignored. " +
                                         "Make the method an instance method by hand, then update its callers.";

    @Override
    public String getDisplayName() {
        return "Spring-proxied methods must not be private, final or static";
    }

    @Override
    public String getDescription() {
        return "Spring applies `@Transactional`, `@Async`, `@Cacheable`, `@Retryable`, `@PreAuthorize`, `@Timed` and similar annotations " +
               "through a proxy that overrides the method. A private, final or static method cannot be overridden, so the annotation " +
               "is silently ignored, and a final method runs on the proxy instance, whose injected fields are null. " +
               "Makes private methods public and removes `final`. Static methods cannot be fixed safely without changing every caller, " +
               "so they are only marked for review. " +
               "Fixes ArchitectureUnitTests rule `SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC");
    }

    @Override
    @SuppressWarnings("unchecked")
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext>[] usesAny = SpringProxiedAnnotations.MUST_BE_OVERRIDABLE.stream()
                .map(type -> new UsesType<ExecutionContext>(type, false))
                .toArray(TreeVisitor[]::new);
        return Preconditions.check(Preconditions.or(usesAny), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (!MethodModifiers.hasAnyAnnotation(m, SpringProxiedAnnotations.MUST_BE_OVERRIDABLE)) {
                    return m;
                }
                if (m.hasModifier(J.Modifier.Type.Final)) {
                    m = MethodModifiers.remove(m, J.Modifier.Type.Final);
                }
                if (m.hasModifier(J.Modifier.Type.Static)) {
                    return SearchResult.found(m, STATIC_MESSAGE);
                }
                if (m.hasModifier(J.Modifier.Type.Private)) {
                    m = MethodModifiers.setAccess(m, J.Modifier.Type.Public);
                }
                return m;
            }
        });
    }
}
