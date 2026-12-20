---
type: component
title: "Shared helpers: modifiers and annotation lists"
description: The package-private helpers every recipe builds on, MethodModifiers for formatting-preserving modifier edits, and JUnit5TestMethods and SpringProxiedAnnotations for the annotation lists that decide which methods a recipe touches.
tags: [helpers, modifiers, annotations, formatting]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-20T20:21:57.629Z
sources:
  - id: openwiki-source-dc0f08e3659583411aa091ca
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/JUnit5TestMethods.java
  - id: openwiki-source-695652fcf188012b8d860921
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/MethodModifiers.java
  - id: openwiki-source-3aaa04a237e99937b04605db
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedAnnotations.java
generated: { by: "claude-code", at: "2026-12-20T20:21:57.629Z" }
---

# Shared helpers: modifiers and annotation lists

Three package-private classes hold the logic the recipes share. None is a recipe; consumers never see them.

## MethodModifiers

`MethodModifiers` edits a method's modifiers in the OpenRewrite syntax tree without disturbing the surrounding formatting.
OpenRewrite keeps whitespace in each element's *prefix*, so naively deleting the first modifier would also delete the
newline and indentation in front of it. The helper moves that prefix to whatever now comes first.

| Method | Behavior |
|---|---|
| `hasAnyAnnotation(method, types)` | True when a leading annotation or an annotation attached to a modifier (for example `public @Transactional void`) has one of the fully qualified types |
| `remove(method, type)` | Removes one modifier. If it was first, its prefix goes to the next modifier or, when none remains, to the type parameters, the return type, or (for a constructor) the name |
| `setAccess(method, access)` | Replaces an existing `public`/`protected`/`private` keyword in place. For a package-private method it inserts the keyword in front of all other modifiers, taking over the old leading whitespace. `null` means package-private, which removes the access modifier |

Invariants:

- A modifier that carries annotations of its own is never removed, so an edit can't silently drop an annotation. The method is
  returned unchanged instead.
- `setAccess` is idempotent: if the method already has the requested access level it is returned as is, which keeps
  OpenRewrite's "changes in only one cycle" check satisfied.

## JUnit5TestMethods

`JUnit5TestMethods.TEST_ANNOTATIONS` lists the annotations that make JUnit Jupiter run a method: `@Test`, `@RepeatedTest`,
`@TestFactory`, `@TestTemplate` and `@ParameterizedTest`. ArchitectureUnitTests only checks `@Test`; the recipes cover the
whole set because Jupiter skips any of them on a static or private method. `isTest` is `hasAnyAnnotation` over that list.
Custom annotations meta-annotated with `@Test` are not recognised.

## SpringProxiedAnnotations

Two lists mirror ArchitectureUnitTests rule definitions exactly, so the recipes act on the same methods the rules report:

- `MUST_BE_OVERRIDABLE`: the annotations checked by `SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC`.
  These are Spring transactions, caching, `@Async`, resilience and retry, Spring Security and Jakarta security, and
  Micrometer `@Timed`/`@Counted`/`@Observed`.
- `SELF_INVOCATION`: the narrower list checked by `SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS`. These are
  Spring transactions, caching, `@Async` and Spring Security pre/post/secured.

When ArchitectureUnitTests adds an annotation to either rule, add it here too.

## Related pages

- [Architecture overview](overview.md)
- [JUnit 5 recipes](../recipes/junit5-recipes.md)
- [Spring proxy visibility recipes](../recipes/spring-proxy-visibility-recipes.md)
