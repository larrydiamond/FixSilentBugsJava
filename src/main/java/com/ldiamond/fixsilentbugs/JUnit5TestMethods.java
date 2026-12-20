package com.ldiamond.fixsilentbugs;

import org.openrewrite.java.tree.J;

import java.util.Arrays;
import java.util.List;

/**
 * Recognises JUnit 5 test methods.
 */
final class JUnit5TestMethods {

    /**
     * Annotations that make JUnit Jupiter run a method as a test. Jupiter skips any of them on a static or private method without failing the build.
     */
    static final List<String> TEST_ANNOTATIONS = Arrays.asList(
            "org.junit.jupiter.api.Test",
            "org.junit.jupiter.api.RepeatedTest",
            "org.junit.jupiter.api.TestFactory",
            "org.junit.jupiter.api.TestTemplate",
            "org.junit.jupiter.params.ParameterizedTest");

    private JUnit5TestMethods() {
    }

    static boolean isTest(J.MethodDeclaration method) {
        return MethodModifiers.hasAnyAnnotation(method, TEST_ANNOTATIONS);
    }
}
