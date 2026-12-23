package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RemoveAnnotationVisitor;
import org.openrewrite.java.tree.J;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * JUnit Jupiter runs a method once for every test annotation it carries. With both {@code @Test} and
 * {@code @ParameterizedTest}, the extra {@code @Test} run has no arguments and fails with a
 * {@code ParameterResolutionException}; with {@code @RepeatedTest} it runs one time more than asked.
 */
public class TestMethodsShouldNotHaveCompetingAnnotations extends Recipe {

    private static final String TEST = "org.junit.jupiter.api.Test";
    private static final List<String> OTHER_TEST_ANNOTATIONS = Arrays.asList(
            "org.junit.jupiter.params.ParameterizedTest",
            "org.junit.jupiter.api.RepeatedTest",
            "org.junit.jupiter.api.TestFactory",
            "org.junit.jupiter.api.TestTemplate");

    @Override
    public String getDisplayName() {
        return "Test methods should not have competing test annotations";
    }

    @Override
    public String getDescription() {
        return "Removes `@Test` from methods that also have `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or " +
               "`@TestTemplate`, so that JUnit Jupiter runs each test the way its other annotation says, and only once.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S5967");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (!MethodModifiers.hasAnyAnnotation(m, Collections.singleton(TEST)) ||
                    !MethodModifiers.hasAnyAnnotation(m, OTHER_TEST_ANNOTATIONS)) {
                    return m;
                }
                maybeRemoveImport(TEST);
                return (J.MethodDeclaration) new RemoveAnnotationVisitor(new AnnotationMatcher("@" + TEST))
                        .visitNonNull(m, ctx, getCursor().getParentOrThrow());
            }
        };
    }
}
