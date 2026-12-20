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
 * Fixes ArchitectureUnitTests rule {@code JUNIT5_TESTS_CANT_BE_PRIVATE}.
 */
public class JUnit5TestsCantBePrivate extends Recipe {

    @Override
    public String getDisplayName() {
        return "JUnit 5 test methods must not be private";
    }

    @Override
    public String getDescription() {
        return "JUnit Jupiter silently skips test methods that are `private`, so the test never runs and never fails. " +
               "Makes methods annotated with `@Test`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate` or `@ParameterizedTest` package-private, the JUnit 5 convention. " +
               "Fixes ArchitectureUnitTests rule `JUNIT5_TESTS_CANT_BE_PRIVATE`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("JUNIT5_TESTS_CANT_BE_PRIVATE");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>("org.junit.jupiter..*", false), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (m.hasModifier(J.Modifier.Type.Private) && JUnit5TestMethods.isTest(m)) {
                    m = MethodModifiers.remove(m, J.Modifier.Type.Private);
                }
                return m;
            }
        });
    }
}
