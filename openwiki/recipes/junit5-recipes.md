---
type: recipe
title: JUnit 5 recipes
description: JUnit5TestsCantBeStatic and JUnit5TestsCantBePrivate, which make JUnit Jupiter test methods that are silently skipped because they are static or private into methods JUnit runs, and TestMethodsShouldNotHaveCompetingAnnotations (SonarQube S5967), which removes an extra @Test that makes Jupiter run a method twice.
tags: [junit5, testing, recipes, modifiers, sonarqube]
sources:
  - id: openwiki-source-2cba1d2c6df8b747608c0669
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/JUnit5TestsCantBePrivate.java
  - id: openwiki-source-366e1b53a79a38aaa3abcff7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/JUnit5TestsCantBeStatic.java
  - id: openwiki-source-b06d3e58f57324c5c66b4d34
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/TestMethodsShouldNotHaveCompetingAnnotations.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-cb4b205ad41b52281756d47a
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/CompetingTestAnnotationsTest.java
  - id: openwiki-source-454bea83a75cb2995659521f
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/JUnit5TestsTest.java
generated: { by: "claude-code", at: "2026-12-25T21:32:02.665Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-25T21:32:02.665Z
---

# JUnit 5 recipes

JUnit Jupiter does not run a test method that is `static` or `private`. It doesn't fail either, so the test looks green while
checking nothing. ArchitectureUnitTests reports these through `JUNIT5_TESTS_CANT_BE_STATIC` and
`JUNIT5_TESTS_CANT_BE_PRIVATE`. A third, SonarQube-driven recipe fixes the opposite problem: a method that Jupiter runs
once too often. The composite `FixSilentJUnit5Bugs` runs all three.

| Recipe | Change |
|---|---|
| `JUnit5TestsCantBeStatic` | Removes `static` from test methods |
| `JUnit5TestsCantBePrivate` | Removes `private`, leaving the method package-private (the JUnit 5 convention) |
| `TestMethodsShouldNotHaveCompetingAnnotations` (S5967) | Removes `@Test` from a method that also has `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or `@TestTemplate` |

## Behavior

- **Scope:** a file is only visited when it uses a type under `org.junit.jupiter`. A method is a test when it carries any
  annotation in `JUnit5TestMethods.TEST_ANNOTATIONS`: `@Test`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate` or
  `@ParameterizedTest`. That is wider than the ArchitectureUnitTests rules, which only check `@Test`.
- **Other modifiers:** only the offending modifier is removed. `public static` becomes `public`, and `private static`
  becomes package-private when both recipes run.
- **Formatting:** removal goes through `MethodModifiers.remove`, which keeps line breaks and indentation, including when the
  annotation and the method are on the same line (`@RepeatedTest(2) static void ...`).
- **Left alone:** static or private helper methods without a test annotation, and test methods that are already correct.

## TestMethodsShouldNotHaveCompetingAnnotations

Jupiter runs a method once for each test annotation it carries. Next to `@ParameterizedTest`, the extra `@Test` run has no
arguments and fails with a `ParameterResolutionException`; next to `@RepeatedTest` the method runs one time more than
asked. The recipe removes `org.junit.jupiter.api.Test` with OpenRewrite's `RemoveAnnotationVisitor` and drops the import
when nothing else uses it. A method with only `@Test`, or only one of the other annotations, is left alone. It has no
`UsesType` precondition and returns `RSPEC-S5967` as its only tag.

## Limitations

- Removing `static` from a test method that other code calls statically would break that code. Test methods are rarely
  called that way.
- Custom annotations meta-annotated with `@Test` are not recognised.

## Tests

`JUnit5TestsTest` covers each recipe separately, the combined `private static` case through the `FixSilentJUnit5Bugs`
composite, and a no-change case. `CompetingTestAnnotationsTest` covers the competing-annotation recipe: `@Test` removed
next to `@ParameterizedTest` and `@RepeatedTest`, a plain `@Test` method kept, and the unused import removed next to
`@TestFactory`.

## Related pages

- [Shared helpers](../architecture/shared-helpers.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
