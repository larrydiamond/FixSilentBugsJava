---
type: architecture
title: Architecture overview
description: How the FixSilentBugsJava recipe library is organized into imperative OpenRewrite recipes, declarative composite recipes and shared helpers, and how it relates to the ArchitectureUnitTests and transtator rules it reimplements.
tags: [architecture, openrewrite, recipes, overview]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-22T00:02:10.492Z
sources:
  - id: openwiki-source-5332caa67e8393f94a11deae
    resource: repo://calm.json
  - id: openwiki-source-1b48da841f79f97d931935b7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/AsyncMethodsMustBePublic.java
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
generated: { by: "claude-code", at: "2026-12-22T00:02:10.492Z" }
---

# Architecture overview

FixSilentBugsJava (`com.ldiamond:fixsilentbugsjava`) is a library of [OpenRewrite](https://docs.openrewrite.org) recipes.
The recipes come from two rule sources by the same author:

- [ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests), whose ArchUnit rules detect silent bugs:
  JUnit 5 tests that never run, Spring proxy annotations that are ignored, `Optional` methods that return null.
- [transtator](https://github.com/larrydiamond/transtator), an earlier JavaParser-based source fixer. Only its rules that
  OpenRewrite lacked were reimplemented here; the README lists the existing OpenRewrite recipes that cover the rest.

The library has no runtime of its own; an OpenRewrite build plugin in the consumer's build loads it and runs the recipes over
the consumer's sources. `calm.json` at the repository root models these systems in FINOS CALM, including both rule sources.

## Layers

| Layer | Where | Role |
|---|---|---|
| Composite recipes | `src/main/resources/META-INF/rewrite/fix-silent-bugs.yml` | The names consumers activate: `FixSilentBugs` (every bug fix), the groups `FixSilentJUnit5Bugs`, `FixSilentSpringProxyBugs`, `FixSilentConcurrencyBugs`, and the separate `CodeCleanups` |
| Imperative recipes | `src/main/java/com/ldiamond/fixsilentbugs/*.java` (public classes) | One `Recipe` (or `ScanningRecipe`) subclass per fix |
| Shared helpers | `MethodModifiers`, `FieldModifiers`, `JUnit5TestMethods`, `SpringProxiedAnnotations` (package-private) | Formatting-preserving modifier edits, field identity, and the annotation lists that define which methods are in scope |

## Composite structure

`FixSilentBugs` runs the bug fixes only: `FixSilentJUnit5Bugs`, `FixSilentSpringProxyBugs`,
`OptionalMethodsShouldNotReturnNull`, `FixSilentConcurrencyBugs` and `CatchBlockErrorLogsMustIncludeException`.

`CodeCleanups` is deliberately outside `FixSilentBugs`. Its recipes change style or remove noise rather than fix code that
silently misbehaves, so a consumer who activates `FixSilentBugs` does not get them unless they also activate `CodeCleanups`.

Within `FixSilentSpringProxyBugs` the order matters: the visibility recipes run before the self-invocation recipe, so a
method made overridable first is then reached through the proxy.

## Recipe families

| Family | Recipes | Composite | Page |
|---|---|---|---|
| JUnit 5 | `JUnit5TestsCantBeStatic`, `JUnit5TestsCantBePrivate` | `FixSilentJUnit5Bugs` | [JUnit 5 recipes](../recipes/junit5-recipes.md) |
| Spring proxy visibility | `AsyncMethodsMustBePublic`, `SpringProxiedMethodsMustNotBePrivateFinalOrStatic` | `FixSilentSpringProxyBugs` | [Spring proxy visibility recipes](../recipes/spring-proxy-visibility-recipes.md) |
| Spring self-invocation | `SpringProxiedMethodsShouldNotBeCalledInsideSameClass` | `FixSilentSpringProxyBugs` | [Spring self-invocation recipe](../recipes/spring-self-invocation-recipe.md) |
| Optional | `OptionalMethodsShouldNotReturnNull` | `FixSilentBugs` | [Optional null recipe](../recipes/optional-null-recipe.md) |
| Concurrency (transtator) | `DoubleCheckedLockingFieldsMustBeVolatile`, `StaticFormatsAndCalendarsMustBeThreadLocal` | `FixSilentConcurrencyBugs` | [Concurrency recipes](../recipes/concurrency-recipes.md) |
| Logging (transtator) | `CatchBlockErrorLogsMustIncludeException` (bug fix), `RemovePrintStackTraceOfLoggedException` (cleanup) | `FixSilentBugs` / `CodeCleanups` | [Logging recipes](../recipes/logging-recipes.md) |
| Field modifiers (transtator) | `FinalFieldsWithConstantValuesShouldBeStatic`, `PublicStaticFieldsShouldBeFinal` | `CodeCleanups` | [Field modifier recipes](../recipes/field-modifier-recipes.md) |

## Common recipe shape

Most imperative recipes follow the same pattern:

1. `getDisplayName`/`getDescription` explain the bug. ArchitectureUnitTests recipes return the rule keys they fix from
   `getTags`; transtator recipes name the transtator rule they reimplement in the description and tag a topic such as
   `concurrency` or `logging`.
2. `getVisitor` wraps a `JavaIsoVisitor` in a precondition (`UsesType` or `UsesMethod`, combined with `Preconditions.or`
   where several types qualify), so a source file is only visited when it references the relevant API. The double-checked
   locking and field modifier recipes have no precondition, because the code they look for uses no particular type.
3. The visitor matches on fully qualified types via OpenRewrite type attribution, not on simple names, so a project's own
   annotation or class that happens to be called `Test`, `Nullable` or `Logger` is not touched.
4. When a change cannot be made safely, the recipe either leaves the code alone or attaches a `SearchResult` marker
   instead of editing. Markers appear in dry-run output as `/*~~(message)~~>*/` comments; static proxied methods and
   self-calls in non-bean classes are handled this way.

`PublicStaticFieldsShouldBeFinal` is the one `ScanningRecipe`: it reads every source file before editing any, because a
public field can be assigned from anywhere in the repository.

## Relationship to the rule sources

There is no code dependency on either rule source. For ArchitectureUnitTests, this library mirrors the rule definitions: the
annotation lists in `SpringProxiedAnnotations` copy the lists in the corresponding `ArchitectureRule` entries, so a change to
one of those rules needs the matching change here. Rules that describe design choices rather than silent bugs (layering,
naming, legacy collections, JPA coupling) are deliberately not fixed; the README lists them.

For transtator, the recipes keep each rule's intent but not always its fix: double-checked locking gets `volatile` instead of
a `synchronized` method, and static formatters get a `ThreadLocal` instead of losing `static`. The family pages explain why.

## Related pages

- [Shared helpers](shared-helpers.md)
- [Adding or changing a recipe](../workflows/adding-a-recipe.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
