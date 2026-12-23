package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Spring MVC calls a private {@code @RequestMapping} method by reflection, so it seems to work. But when the controller is
 * proxied, for {@code @Transactional}, {@code @PreAuthorize}, {@code @Validated} or any other aspect, the proxy cannot
 * override a private method: the call skips the aspect and runs on the proxy instance, whose injected fields are null.
 */
public class RequestMappingMethodsMustNotBePrivate extends Recipe {

    private static final List<String> MAPPINGS = Arrays.asList(
            "org.springframework.web.bind.annotation.RequestMapping",
            "org.springframework.web.bind.annotation.GetMapping",
            "org.springframework.web.bind.annotation.PostMapping",
            "org.springframework.web.bind.annotation.PutMapping",
            "org.springframework.web.bind.annotation.DeleteMapping",
            "org.springframework.web.bind.annotation.PatchMapping");

    @Override
    public String getDisplayName() {
        return "`@RequestMapping` methods should not be `private`";
    }

    @Override
    public String getDescription() {
        return "Makes private `@RequestMapping`, `@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping` and " +
               "`@PatchMapping` methods `public`, so that a proxied controller still applies its aspects and has its " +
               "injected fields when the method runs.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3751");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (m.hasModifier(J.Modifier.Type.Private) && MethodModifiers.hasAnyAnnotation(m, MAPPINGS)) {
                    return MethodModifiers.setAccess(m, J.Modifier.Type.Public);
                }
                return m;
            }
        };
    }
}
