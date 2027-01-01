---
type: architecture
title: Architecture overview
description: How the FixSilentBugsJava recipe library is organized into imperative OpenRewrite recipes, declarative composite recipes and shared helpers, and how it relates to the ArchitectureUnitTests rules, SonarQube Java rules and code cleanup rules it implements.
tags: [architecture, openrewrite, recipes, overview]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-30T01:50:47.327Z
sources:
  - id: openwiki-source-5332caa67e8393f94a11deae
    resource: repo://calm.json
  - id: openwiki-source-1b48da841f79f97d931935b7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/AsyncMethodsMustBePublic.java
  - id: openwiki-source-c8efde294ba13b8e0ebc4daa
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CaseInsensitiveRegexShouldUseUnicodeCase.java
  - id: openwiki-source-50431486230e3a31e1ebc434
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CatchBlockErrorLogsMustIncludeException.java
  - id: openwiki-source-ddd4dbc444bd33a086d71f3b
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/DoubleCheckedLockingFieldsMustBeVolatile.java
  - id: openwiki-source-366e1b53a79a38aaa3abcff7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/JUnit5TestsCantBeStatic.java
  - id: openwiki-source-9fbec1bb4fee77580e9649e9
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/OptionalMethodsShouldNotReturnNull.java
  - id: openwiki-source-0ed0fa73051bc05d91b7b36d
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/PublicStaticFieldsShouldBeFinal.java
  - id: openwiki-source-e3710d3afc3e133a0ab64a72
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedMethodsMustNotBePrivateFinalOrStatic.java
  - id: openwiki-source-e0ad7208c0ba6e12ef0facf5
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedMethodsShouldNotBeCalledInsideSameClass.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
generated: { by: "claude-code", at: "2026-12-30T01:50:47.327Z" }
---

# Architecture overview

FixSilentBugsJava (`com.ldiamond:fixsilentbugsjava`) is a library of [OpenRewrite](https://docs.openrewrite.org) recipes.
The recipes implement these sets of rules:

- The rules of [ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests), the companion library whose
  ArchUnit rules detect silent bugs: JUnit 5 tests that never run, Spring proxy annotations that are ignored, `Optional`
  methods that return null.
- [SonarQube's Java rules](https://rules.sonarsource.com/java/) that report code which compiles and usually works but gives
  wrong answers for some inputs, such as a `compareTo` result checked for exactly `-1` or `BigDecimal` compared with
  `equals`. Only rules with no OpenRewrite or Moderne recipe are implemented, and each recipe is tagged with its RSPEC id.
- [SonarQube's Java rules](https://rules.sonarsource.com/java/) on annotations and threads: a JUnit test with competing
  test annotations, Spring and JPA classes that cannot be subclassed, `@Transactional` that commits on a checked exception,
  `volatile` counters, synchronization that is missing or has no effect, and annotations that do nothing where they are.
- Code cleanup rules: unsafe sharing between threads, error logs that lose the exception, and field modifiers. Only the
  ones OpenRewrite lacked are implemented here; the README lists the existing OpenRewrite recipes that cover the rest.
- [SonarQube's Java rules](https://rules.sonarsource.com/java/) on regular expressions that can be written more simply,
  such as `a{1}`, `[0-9]` or `cat|dog|cat`. These are cleanups: each rewrite matches exactly the same text.

The library has no runtime of its own; an OpenRewrite build plugin in the consumer's build loads it and runs the recipes over
the consumer's sources. `calm.json` at the repository root models these systems in FINOS CALM, with ArchitectureUnitTests as the one external rule source; SonarQube appears there only as the CI analysis service, and the SonarQube and code cleanup rules have no node of their own.

## Layers

| Layer | Where | Role |
|---|---|---|
| Composite recipes | `src/main/resources/META-INF/rewrite/fix-silent-bugs.yml` | The names consumers activate: `FixSilentBugs` (every bug fix), the groups `FixSilentJUnit5Bugs`, `FixSilentSpringProxyBugs`, `FixSilentConcurrencyBugs`, `FixSilentComparisonAndValueBugs`, and the separate `CodeCleanups`, which also runs `SimplifyRegularExpressions` and `RemoveRedundantJavaCode` |
| Imperative recipes | `src/main/java/com/ldiamond/fixsilentbugs/*.java` (public classes) | One `Recipe` (or `ScanningRecipe`) subclass per fix |
| Shared helpers | `ClassModifiers`, `MethodModifiers`, `FieldModifiers`, `JUnit5TestMethods`, `SpringProxiedAnnotations`, `Enclosing`, `RegexArguments`, `RegexLiterals`, `Regex`, `RegexSplicing` (package-private) | Formatting-preserving modifier edits on classes, methods and fields, class and method annotation checks, field identity, the annotation lists that define which methods are in scope, the method a `return` belongs to, the `String` methods that take a regular expression, and the base class, parser and splicing helper shared by the regex cleanup recipes |

## Composite structure

`FixSilentBugs` runs the bug fixes only: `FixSilentJUnit5Bugs`, `FixSilentSpringProxyBugs`,
`OptionalMethodsShouldNotReturnNull`, `FixSilentConcurrencyBugs`, `CatchBlockErrorLogsMustIncludeException` and
`FixSilentComparisonAndValueBugs`. The fixes in that last group change behaviour on purpose, to what the code evidently
meant: a `BigDecimal` comparison that now ignores scale, a `throw` that was missing.

`CodeCleanups` is deliberately outside `FixSilentBugs`. Its recipes change style or remove noise rather than fix code that
silently misbehaves, so a consumer who activates `FixSilentBugs` does not get them unless they also activate `CodeCleanups`.
Its last two entries are composites: `SimplifyRegularExpressions`, the nine regex cleanups, and `RemoveRedundantJavaCode`,
nine recipes that remove code repeating what Java already implies. A consumer can also activate either on its own.

Within `FixSilentSpringProxyBugs` the order matters: the visibility recipes run before the self-invocation recipe, so a
method made overridable first is then reached through the proxy. The four SonarQube recipes in that group
(`RequestMappingMethodsMustNotBePrivate`, `ConfigurationClassesMustNotBeFinal`, `JpaEntitiesMustNotBeFinal`,
`TransactionalMethodsShouldRollBackForCheckedExceptions`) run after it and are independent of each other.

`FixSilentJUnit5Bugs` also runs `TestMethodsShouldNotHaveCompetingAnnotations`, and `FixSilentConcurrencyBugs` runs six
SonarQube recipes after the two code cleanup ones. `CodeCleanups` gained the two annotation cleanups,
`RemoveResponseBodyInRestController` and `BeanValidationConstraintsShouldNotBeOnStaticFields`.

## Recipe families

| Family | Recipes | Composite | Page |
|---|---|---|---|
| JUnit 5 | `JUnit5TestsCantBeStatic`, `JUnit5TestsCantBePrivate`, `TestMethodsShouldNotHaveCompetingAnnotations` (SonarQube) | `FixSilentJUnit5Bugs` | [JUnit 5 recipes](../recipes/junit5-recipes.md) |
| Spring proxy visibility | `AsyncMethodsMustBePublic`, `SpringProxiedMethodsMustNotBePrivateFinalOrStatic` | `FixSilentSpringProxyBugs` | [Spring proxy visibility recipes](../recipes/spring-proxy-visibility-recipes.md) |
| Spring self-invocation | `SpringProxiedMethodsShouldNotBeCalledInsideSameClass` | `FixSilentSpringProxyBugs` | [Spring self-invocation recipe](../recipes/spring-self-invocation-recipe.md) |
| Spring and JPA subclassing and rollback (SonarQube) | `RequestMappingMethodsMustNotBePrivate`, `ConfigurationClassesMustNotBeFinal`, `JpaEntitiesMustNotBeFinal`, `TransactionalMethodsShouldRollBackForCheckedExceptions` | `FixSilentSpringProxyBugs` | [Spring and JPA subclassing and rollback recipes](../recipes/spring-and-jpa-subclassing-recipes.md) |
| Optional | `OptionalMethodsShouldNotReturnNull` | `FixSilentBugs` | [Optional null recipe](../recipes/optional-null-recipe.md) |
| Concurrency (code cleanup and SonarQube) | `DoubleCheckedLockingFieldsMustBeVolatile`, `StaticFormatsAndCalendarsMustBeThreadLocal`; SonarQube: `VolatileCompoundOperationsShouldUseAtomics`, `DoubleCheckedLockingShouldAssignLast`, `OverridesOfSynchronizedMethodsShouldBeSynchronized`, `GettersAndSettersShouldBeSynchronizedInPairs`, `ReadObjectShouldNotBeSynchronized`, `ScheduledThreadPoolMaximumSizeShouldNotBeSet` | `FixSilentConcurrencyBugs` | [Concurrency recipes](../recipes/concurrency-recipes.md) |
| Logging (code cleanup) | `CatchBlockErrorLogsMustIncludeException` (bug fix), `RemovePrintStackTraceOfLoggedException` (cleanup) | `FixSilentBugs` / `CodeCleanups` | [Logging recipes](../recipes/logging-recipes.md) |
| Comparisons and values (SonarQube) | `CompareToResultsShouldNotBeCheckedForSpecificValues`, `CompareToShouldNotReturnIntegerMinValue`, `BigDecimalEqualsShouldBeCompareTo`, `ImmutableCollectionFactoriesShouldNotHaveDuplicates`, `BareDotShouldNotBeUsedAsRegex`, `PipeAndFileSeparatorShouldBeQuotedInRegex`, `ToStringShouldNotReturnNull`, `CreatedExceptionsShouldBeThrown`, `RandomIntegersShouldUseNextInt`, `HardCodedMathConstantsShouldUseMathFields`, `CaseInsensitiveRegexShouldUseUnicodeCase` | `FixSilentComparisonAndValueBugs` | [Comparison and value recipes](../recipes/comparison-and-value-recipes.md) |
| Field modifiers (code cleanup) | `FinalFieldsWithConstantValuesShouldBeStatic`, `PublicStaticFieldsShouldBeFinal` | `CodeCleanups` | [Field modifier recipes](../recipes/field-modifier-recipes.md) |
| Annotation cleanups (SonarQube) | `RemoveResponseBodyInRestController`, `BeanValidationConstraintsShouldNotBeOnStaticFields` | `CodeCleanups` | [Annotation cleanup recipes](../recipes/annotation-cleanup-recipes.md) |
| Regex cleanups (SonarQube) | `RedundantRegexQuantifiersShouldBeRemoved`, `RegexQuantifiersAndClassesShouldBeConcise`, `SingleCharacterClassesShouldBeReplaced`, `SuperfluousNonCapturingGroupsShouldBeRemoved`, `EmptyRegexGroupsShouldBeRemoved`, `DuplicateCharactersInRegexClassesShouldBeRemoved`, `SingleCharacterAlternationsShouldBeClasses`, `RepeatedRegexSpacesShouldUseQuantifier`, `RedundantRegexAlternativesShouldBeRemoved` | `SimplifyRegularExpressions`, run by `CodeCleanups` | [Regex cleanup recipes](../recipes/regex-cleanup-recipes.md) |
| Redundant code (SonarQube) | `RedundantRecordMembersShouldBeRemoved`, `PermitsShouldBeOmittedForSubclassesInTheSameFile`, `RecordsShouldNotSetSerialVersionUidToZero`, `ArrowCasesShouldNotEndWithBreak`, `FloatLiteralsShouldNotBeCastFromDouble`, `ArrayInitializersShouldUseShorthand`, `QualifiedThisShouldNotBeUsedUnnecessarily`, `RedundantAbstractMethodsShouldBeRemoved`, `RedundantSupertypesShouldBeRemoved` | `RemoveRedundantJavaCode`, run by `CodeCleanups` | [Redundant code recipes](../recipes/redundant-code-recipes.md) |

## Common recipe shape

Most imperative recipes follow the same pattern:

1. `getDisplayName`/`getDescription` explain the bug. ArchitectureUnitTests recipes return the rule keys they fix from
   `getTags`, SonarQube recipes return their `RSPEC-Snnnn` id, and code cleanup recipes tag a topic such as `concurrency`
   or `logging`.
2. `getVisitor` wraps a `JavaIsoVisitor` in a precondition (`UsesType` or `UsesMethod`, combined with `Preconditions.or`
   where several types qualify), so a source file is only visited when it references the relevant API. The double-checked
   locking, field modifier and SonarQube recipes have no precondition; they check the method, annotation or type at each
   node instead.
3. The visitor matches on fully qualified types via OpenRewrite type attribution, not on simple names, so a project's own
   annotation or class that happens to be called `Test`, `Nullable` or `Logger` is not touched.
4. When a change cannot be made safely, the recipe either leaves the code alone or attaches a `SearchResult` marker
   instead of editing. Markers appear in dry-run output as `/*~~(message)~~>*/` comments; static proxied methods and
   self-calls in non-bean classes are handled this way.

`PublicStaticFieldsShouldBeFinal` is the one `ScanningRecipe`: it reads every source file before editing any, because a
public field can be assigned from anywhere in the repository.

## Relationship to ArchitectureUnitTests

There is no code dependency on ArchitectureUnitTests. This library mirrors the rule definitions: the
annotation lists in `SpringProxiedAnnotations` copy the lists in the corresponding `ArchitectureRule` entries, so a change to
one of those rules needs the matching change here. Rules that describe design choices rather than silent bugs (layering,
naming, legacy collections, JPA coupling) are deliberately not fixed; the README lists them.

The code cleanup recipes choose the fix that is safe in the most code: double-checked locking gets `volatile` rather than a
`synchronized` method, and static formatters get a `ThreadLocal` rather than losing `static`. The family pages explain why.

## Related pages

- [Shared helpers](shared-helpers.md)
- [Spring and JPA subclassing and rollback recipes](../recipes/spring-and-jpa-subclassing-recipes.md)
- [Annotation cleanup recipes](../recipes/annotation-cleanup-recipes.md)
- [Comparison and value recipes](../recipes/comparison-and-value-recipes.md)
- [Regex cleanup recipes](../recipes/regex-cleanup-recipes.md)
- [Redundant code recipes](../recipes/redundant-code-recipes.md)
- [Adding or changing a recipe](../workflows/adding-a-recipe.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
