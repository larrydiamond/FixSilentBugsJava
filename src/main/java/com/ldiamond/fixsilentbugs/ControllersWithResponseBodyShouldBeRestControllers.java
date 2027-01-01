package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RemoveAnnotationVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static java.util.Objects.requireNonNull;

/**
 * {@code @RestController} is {@code @Controller} plus {@code @ResponseBody}. A {@code @Controller} that puts
 * {@code @ResponseBody} on the class, or on every one of its handler methods, is a REST controller, and saying so with
 * {@code @RestController} keeps a handler added later from rendering a view by accident.
 */
public class ControllersWithResponseBodyShouldBeRestControllers extends Recipe {

    private static final String CONTROLLER = "org.springframework.stereotype.Controller";
    private static final String REST_CONTROLLER = "org.springframework.web.bind.annotation.RestController";
    private static final String RESPONSE_BODY = "org.springframework.web.bind.annotation.ResponseBody";
    private static final AnnotationMatcher RESPONSE_BODY_MATCHER = new AnnotationMatcher("@" + RESPONSE_BODY);

    private static final List<String> HANDLER_ANNOTATIONS = List.of(
            "org.springframework.web.bind.annotation.RequestMapping",
            "org.springframework.web.bind.annotation.GetMapping",
            "org.springframework.web.bind.annotation.PostMapping",
            "org.springframework.web.bind.annotation.PutMapping",
            "org.springframework.web.bind.annotation.DeleteMapping",
            "org.springframework.web.bind.annotation.PatchMapping",
            "org.springframework.web.bind.annotation.ExceptionHandler");

    @Override
    public String getDisplayName() {
        return "Controllers that only return response bodies should be `@RestController`s";
    }

    @Override
    public String getDescription() {
        return "Replaces `@Controller` with `@RestController` on a class annotated with `@ResponseBody`, or whose " +
               "handler methods are all annotated with `@ResponseBody`, and removes the `@ResponseBody` annotations " +
               "that `@RestController` implies.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6833");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (!isControllerReturningBodies(cd)) {
                    return cd;
                }
                cd = cd.withLeadingAnnotations(requireNonNull(ListUtils.map(cd.getLeadingAnnotations(), annotation ->
                        TypeUtils.isOfClassType(annotation.getType(), CONTROLLER) ? restController(annotation) : annotation)));
                cd = (J.ClassDeclaration) new RemoveAnnotationVisitor(RESPONSE_BODY_MATCHER)
                        .visitNonNull(cd, ctx, getCursor().getParentOrThrow());
                // Removing first keeps the package's import count from reaching the star import threshold.
                maybeRemoveImport(CONTROLLER);
                maybeRemoveImport(RESPONSE_BODY);
                maybeAddImport(REST_CONTROLLER);
                return cd;
            }
        };
    }

    private static boolean isControllerReturningBodies(J.ClassDeclaration cd) {
        if (!hasAnnotation(cd.getLeadingAnnotations(), CONTROLLER) || hasAnnotation(cd.getLeadingAnnotations(), REST_CONTROLLER)) {
            return false;
        }
        if (hasAnnotation(cd.getLeadingAnnotations(), RESPONSE_BODY)) {
            return true;
        }
        int handlers = 0;
        for (Statement statement : cd.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration method && isHandler(method)) {
                if (!hasAnnotation(method.getLeadingAnnotations(), RESPONSE_BODY)) {
                    return false;
                }
                handlers++;
            }
        }
        return handlers > 0;
    }

    private static boolean isHandler(J.MethodDeclaration method) {
        for (String handler : HANDLER_ANNOTATIONS) {
            if (hasAnnotation(method.getLeadingAnnotations(), handler)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAnnotation(List<J.Annotation> annotations, String type) {
        for (J.Annotation annotation : annotations) {
            if (TypeUtils.isOfClassType(annotation.getType(), type)) {
                return true;
            }
        }
        return false;
    }

    /*
     * The annotation with its type changed to @RestController, keeping its arguments: both take the bean name as value.
     */
    private static J.Annotation restController(J.Annotation controller) {
        J.Identifier name = new J.Identifier(Tree.randomId(), controller.getAnnotationType().getPrefix(), Markers.EMPTY,
                Collections.emptyList(), "RestController", JavaType.ShallowClass.build(REST_CONTROLLER), null);
        return controller.withAnnotationType(name);
    }
}
