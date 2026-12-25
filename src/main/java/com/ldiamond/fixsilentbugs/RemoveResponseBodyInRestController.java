package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RemoveAnnotationVisitor;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Set;

/**
 * {@code @RestController} is {@code @Controller} plus {@code @ResponseBody} on every handler, so a {@code @ResponseBody}
 * on the class or on one of its methods says nothing new.
 */
public class RemoveResponseBodyInRestController extends Recipe {

    private static final String REST_CONTROLLER = "org.springframework.web.bind.annotation.RestController";
    private static final AnnotationMatcher RESPONSE_BODY = new AnnotationMatcher("@org.springframework.web.bind.annotation.ResponseBody");

    @Override
    public String getDisplayName() {
        return "Remove `@ResponseBody` from `@RestController` classes";
    }

    @Override
    public String getDescription() {
        return "Removes `@ResponseBody` from `@RestController` classes and their methods, where it repeats what " +
               "`@RestController` already implies.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6837");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                if (!ClassModifiers.hasAnyAnnotation(classDecl, Collections.singleton(REST_CONTROLLER))) {
                    return super.visitClassDeclaration(classDecl, ctx);
                }
                J.ClassDeclaration cd = (J.ClassDeclaration) new RemoveAnnotationVisitor(RESPONSE_BODY)
                        .visitNonNull(classDecl, ctx, getCursor().getParentOrThrow());
                maybeRemoveImport("org.springframework.web.bind.annotation.ResponseBody");
                return super.visitClassDeclaration(cd, ctx);
            }
        };
    }
}
