---
type: architecture
title: Architecture overview
description: How the FixSilentBugsJava recipe library is organized into imperative OpenRewrite recipes, declarative composite recipes and shared helpers, and how it relates to the ArchitectureUnitTests rules it fixes.
tags: [architecture, openrewrite, recipes, overview]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-20T20:21:57.629Z
sources:
  - id: openwiki-source-1b48da841f79f97d931935b7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/AsyncMethodsMustBePublic.java
  - id: openwiki-source-366e1b53a79a38aaa3abcff7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/JUnit5TestsCantBeStatic.java
  - id: openwiki-source-9fbec1bb4fee77580e9649e9
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/OptionalMethodsShouldNotReturnNull.java
  - id: openwiki-source-e3710d3afc3e133a0ab64a72
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedMethodsMustNotBePrivateFinalOrStatic.java
  - id: openwiki-source-e0ad7208c0ba6e12ef0facf5
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedMethodsShouldNotBeCalledInsideSameClass.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
generated: { by: "claude-code", at: "2026-12-20T20:21:57.629Z" }
---

# Architecture overview

FixSilentBugsJava (`com.ldiamond:fixsilentbugsjava`) is a library of [OpenRewrite](https://docs.openrewrite.org) recipes.
Each recipe fixes the code reported by one or more rules of the companion library
[ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests): code that compiles and runs but silently does
the wrong thing. The library has no runtime of its own; an OpenRewrite build plugin in the consumer's build loads it and runs
the recipes over the consumer's sources. `calm.json` at the repository root models these systems in FINOS CALM.

## Layers

| Layer | Where | Role |
|---|---|---|
| Composite recipes | `src/main/resources/META-INF/rewrite/fix-silent-bugs.yml` | The names consumers activate: `FixSilentBugs` (everything), `FixSilentJUnit5Bugs`, `FixSilentSpringProxyBugs` |
| Imperative recipes | `src/main/java/com/ldiamond/fixsilentbugs/*.java` (public classes) | One `Recipe` subclass per fix, each tagged with the ArchitectureUnitTests rule keys it fixes |
| Shared helpers | `MethodModifiers`, `JUnit5TestMethods`, `SpringProxiedAnnotations` (package-private) | Formatting-preserving modifier edits and the annotation lists that define which methods are in scope |

The composite `FixSilentBugs` runs the two group recipes plus `OptionalMethodsShouldNotReturnNull`. Within
`FixSilentSpringProxyBugs` the order matters: the visibility recipes run before the self-invocation recipe, so a method made
overridable first is then reached through the proxy.

## Recipe families

- **JUnit 5** – `JUnit5TestsCantBeStatic`, `JUnit5TestsCantBePrivate`. See [JUnit 5 recipes](../recipes/junit5-recipes.md).
- **Spring proxy visibility** – `AsyncMethodsMustBePublic`, `SpringProxiedMethodsMustNotBePrivateFinalOrStatic`.
  See [Spring proxy visibility recipes](../recipes/spring-proxy-visibility-recipes.md).
- **Spring self-invocation** – `SpringProxiedMethodsShouldNotBeCalledInsideSameClass`, the only recipe that adds members to
  a class. See [Spring self-invocation recipe](../recipes/spring-self-invocation-recipe.md).
- **Optional** – `OptionalMethodsShouldNotReturnNull`. See [Optional null recipe](../recipes/optional-null-recipe.md).

## Common recipe shape

Every imperative recipe follows the same pattern:

1. `getDisplayName`/`getDescription` explain the silent bug, and `getTags` returns the ArchitectureUnitTests rule keys it
   fixes, so the rule-to-recipe mapping is discoverable from recipe metadata.
2. `getVisitor` wraps a `JavaIsoVisitor` in `Preconditions.check(new UsesType<>(...))`, so a source file is only visited when
   it references the relevant type (JUnit Jupiter, `@Async`, any proxied annotation, or `java.util.Optional`). The Spring
   recipes combine one `UsesType` per annotation with `Preconditions.or`.
3. The visitor matches on fully qualified annotation types via OpenRewrite type attribution, not on simple names, so a
   project's own annotation that happens to be called `Test` or `Nullable` is not touched.
4. When a change cannot be made safely, the recipe attaches a `SearchResult` marker instead of editing. Markers appear in
   dry-run output as `/*~~(message)~~>*/` comments; static proxied methods and self-calls in non-bean classes are handled
   this way.

## Relationship to ArchitectureUnitTests

There is no code dependency between the two libraries. This library mirrors the other's rule definitions: the annotation
lists in `SpringProxiedAnnotations` copy the lists in the corresponding `ArchitectureRule` entries, and each recipe is tagged
with the rule key it fixes. A change to one of those rules (for example a newly proxied annotation) needs the matching change
here. Rules that describe design choices rather than silent bugs (layering, naming, legacy collections, JPA coupling) are
deliberately not fixed; the README lists them.

## Related pages

- [Shared helpers](shared-helpers.md)
- [Adding or changing a recipe](../workflows/adding-a-recipe.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
