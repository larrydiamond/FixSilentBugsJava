---
type: testing
title: Recipe tests and mutation testing
description: How the recipes are tested with OpenRewrite's RewriteTest before/after harness, how the parser classpath is supplied, and the JaCoCo and PIT mutation-testing gates that run in every build.
tags: [testing, rewrite-test, junit5, pitest, mutation-testing, jacoco]
sources:
  - id: openwiki-source-2a9daaac1604f238ef4c63fb
    resource: repo://build.gradle.kts
  - id: openwiki-source-695652fcf188012b8d860921
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/MethodModifiers.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-d7bcd8ca4d7c882de4489b6d
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/ComparisonsTest.java
  - id: openwiki-source-cb4b205ad41b52281756d47a
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/CompetingTestAnnotationsTest.java
  - id: openwiki-source-53773fd00fa7cea27a2b5e2e
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/ConcurrencyTest.java
  - id: openwiki-source-70f49c2a21d606ac4b6badd5
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/FieldModifiersTest.java
  - id: openwiki-source-454bea83a75cb2995659521f
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/JUnit5TestsTest.java
  - id: openwiki-source-79dc077c7ac0837167fc2b37
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/LoggingTest.java
  - id: openwiki-source-944d8744db38664d1a877ec7
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/MethodModifiersTest.java
  - id: openwiki-source-f3c74631132429fc19fdc6ae
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/OptionalMethodsShouldNotReturnNullTest.java
  - id: openwiki-source-35b133193f49fd79488b6952
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RedundantJavaCodeTest.java
  - id: openwiki-source-5462d8d4aa502516cfc82030
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RegexArgumentsTest.java
  - id: openwiki-source-7694891eb2aac717c5b802ac
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RegexParserTest.java
  - id: openwiki-source-db5cf93e7e469cf1c39bce35
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RegexSimplificationsTest.java
  - id: openwiki-source-73ef383ebe0087a8d499c07c
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SonarRecipeMetadataTest.java
  - id: openwiki-source-a92d6748f9dcc649bf585f45
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SpringAndJpaAnnotationsTest.java
  - id: openwiki-source-2bef26374561a8277bb8349b
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SpringProxyTest.java
  - id: openwiki-source-5fad7871fdeb1de9797a4625
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/ValuesTest.java
generated: { by: "claude-code", at: "2026-12-30T01:50:47.327Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-30T01:50:47.327Z
---

# Recipe tests and mutation testing

## Test classes

| Class | Covers |
|---|---|
| `JUnit5TestsTest` | `JUnit5TestsCantBeStatic`, `JUnit5TestsCantBePrivate`, the `FixSilentJUnit5Bugs` composite |
| `CompetingTestAnnotationsTest` | `TestMethodsShouldNotHaveCompetingAnnotations` |
| `SpringProxyTest` | `AsyncMethodsMustBePublic`, `SpringProxiedMethodsMustNotBePrivateFinalOrStatic`, `SpringProxiedMethodsShouldNotBeCalledInsideSameClass` (including custom stereotypes, generic beans, name clashes, fields that are not injected and interfaces), the `FixSilentSpringProxyBugs` composite |
| `OptionalMethodsShouldNotReturnNullTest` | `OptionalMethodsShouldNotReturnNull`, and the recipe running through the top-level `FixSilentBugs` composite |
| `SpringAndJpaAnnotationsTest` | `RequestMappingMethodsMustNotBePrivate`, `ConfigurationClassesMustNotBeFinal`, `JpaEntitiesMustNotBeFinal`, `TransactionalMethodsShouldRollBackForCheckedExceptions`, `RemoveResponseBodyInRestController`, `BeanValidationConstraintsShouldNotBeOnStaticFields` |
| `ConcurrencyTest` | `DoubleCheckedLockingFieldsMustBeVolatile`, `StaticFormatsAndCalendarsMustBeThreadLocal`, the `FixSilentConcurrencyBugs` composite |
| `SynchronizationTest` | `VolatileCompoundOperationsShouldUseAtomics`, `DoubleCheckedLockingShouldAssignLast`, `OverridesOfSynchronizedMethodsShouldBeSynchronized`, `GettersAndSettersShouldBeSynchronizedInPairs`, `ReadObjectShouldNotBeSynchronized`, `ScheduledThreadPoolMaximumSizeShouldNotBeSet` |
| `LoggingTest` | `CatchBlockErrorLogsMustIncludeException`, `RemovePrintStackTraceOfLoggedException` |
| `FieldModifiersTest` | `FinalFieldsWithConstantValuesShouldBeStatic`, `PublicStaticFieldsShouldBeFinal`, the `CodeCleanups` composite |
| `MethodModifiersTest` | The `MethodModifiers` helpers on their own, without a recipe: `hasAnyAnnotation`, `remove`, `add` and `setAccess` on one parsed method at a time, including type parameters, constructors, annotated modifiers and the cases that must return the method unchanged |
| `ComparisonsTest` | `CompareToResultsShouldNotBeCheckedForSpecificValues`, `CompareToShouldNotReturnIntegerMinValue`, `BigDecimalEqualsShouldBeCompareTo` |
| `ValuesTest` | `ImmutableCollectionFactoriesShouldNotHaveDuplicates`, `ToStringShouldNotReturnNull`, `CreatedExceptionsShouldBeThrown`, `RandomIntegersShouldUseNextInt`, `HardCodedMathConstantsShouldUseMathFields` |
| `RegexArgumentsTest` | `BareDotShouldNotBeUsedAsRegex`, `PipeAndFileSeparatorShouldBeQuotedInRegex` |
| `RegexParserTest` | The `Regex` parser and printer and the `RegexLiterals` helpers on their own, without a recipe: regexes that must print back exactly as written, syntax it must refuse, the structure it reads, `sameCharacters` under flags and `javaString` |
| `RegexSimplificationsTest` | The nine regex cleanup recipes, the call, flag and literal checks they share through `RegexLiterals`, and `CaseInsensitiveRegexShouldUseUnicodeCase` |
| `RedundantJavaCodeTest` | The nine redundant code recipes, with separate tests of the record members, `permits` clauses and abstract methods they must keep |
| `SonarRecipeMetadataTest` | Every SonarQube recipe: one parameterized test asserting that its only tag is its `RSPEC-Snnnn` id, its display name is not blank and its description ends with a full stop |

The code cleanup recipes start from a typical before-and-after example and add the cases each recipe must leave alone.
The SonarQube test classes pair each recipe's positive test with one of the code it must leave alone. A new SonarQube
recipe also needs a row in `SonarRecipeMetadataTest.recipes()`; nothing checks that every tagged recipe is listed there.
No test runs the `FixSilentComparisonAndValueBugs` composite. `SimplifyRegularExpressions` and `RemoveRedundantJavaCode`
are loaded only through the `CodeCleanups` composite test in `FieldModifiersTest`, whose samples contain neither a regex
nor redundant code, so no test exercises either composite.
A scanning recipe is tested with two `java(...)` sources in one `rewriteRun`, so the scan sees an assignment in the other file.

## How a recipe test works

Each recipe test class implements OpenRewrite's `RewriteTest`; `RegexParserTest`, `MethodModifiersTest` and
`SonarRecipeMetadataTest` are plain JUnit tests that call helpers or recipe metadata directly. A recipe test calls
`rewriteRun` with one or more `java(before, after)` sources:

- `java(before, after)` asserts that the recipe turns `before` into exactly `after`, including whitespace and import order.
- `java(source)` with a single argument asserts that the recipe makes **no** change. Use it for exclusions.
- Marked-but-unchanged code appears in `after` as `/*~~(message)~~>*/`, so marker messages are asserted verbatim.

`rewriteRun` is the assertion. SonarQube doesn't recognise it, so rule `java:S2699` is suppressed for `src/test/java` in the
build (see [Build, CI and quality analysis](../operations/build-and-ci.md)).

RewriteTest also checks, by default, that:

- the recipe finishes making changes in one cycle, so a recipe must be idempotent on its own output;
- the result has complete type attribution, so inserted identifiers need real types;
- recipe descriptors are valid.

Composite recipes are tested with `spec.recipeFromResources("com.ldiamond.fixsilentbugs...")`, which also verifies that
`fix-silent-bugs.yml` loads.

## Parser classpath

Sample sources reference JUnit, Spring, Jakarta, JSR-305 and JSpecify annotations, and the SLF4J and Log4j 2 logger APIs
(`LoggingTest` uses `classpath("slf4j-api", "log4j-api")`). JDK types such as `SimpleDateFormat` and `java.util.logging`
need no entry. The test parser resolves them by
artifact name from the test runtime classpath, for example `JavaParser.fromJavaVersion().classpath("spring-context", ...)`
in the `defaults` of each class whose samples need it. A class that sets no parser, such as `SpringAndJpaAnnotationsTest`
or `SynchronizationTest`, gets OpenRewrite's default parser, which uses the whole test runtime classpath; that is how the
Spring, Jakarta Persistence and Jakarta Validation samples resolve. Those jars are `testRuntimeOnly` dependencies in `build.gradle.kts`. A new sample that uses
another library needs both a `testRuntimeOnly` dependency and its artifact name in the parser classpath; without them the
types don't resolve and the recipe silently matches nothing.

Write sample imports in sorted order. OpenRewrite places added imports by sort order, and unsorted input produces a different,
still correct, result.

## Coverage and mutation testing

- **JaCoCo:** the XML report is produced after every test run for SonarQube.
- **PIT:** runs as part of `check`, so every `./gradlew build` and every CI run includes it. It mutates the recipe classes
  and reruns the tests; a mutation the tests don't catch "survives". The build fails below 77% mutation score, 88% line
  coverage or 83% test strength, under the measured 88%, 95% and 92%. Reports go to `build/reports/pitest/`. Most surviving and uncovered mutations are in
  `DoubleCheckedLockingShouldAssignLast`, `Regex` and `FinalFieldsWithConstantValuesShouldBeStatic`, which are the best
  places to add tests before raising the floors. `SpringProxyTest` leaves three mutations alive in
  `SpringProxiedMethodsShouldNotBeCalledInsideSameClass`, none of which can change the recipe's output. `MethodModifiersTest` brought `MethodModifiers` down to one
  surviving mutation, a boundary that only matters for modifiers outside the canonical order.

Run only the tests with `./gradlew test`, or only mutation testing with `./gradlew pitest`.

## Related pages

- [Build, CI and quality analysis](../operations/build-and-ci.md)
- [Adding or changing a recipe](../workflows/adding-a-recipe.md)
- [Regex cleanup recipes](../recipes/regex-cleanup-recipes.md)
