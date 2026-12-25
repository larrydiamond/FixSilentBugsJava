---
type: recipe
title: Spring proxy visibility recipes
description: AsyncMethodsMustBePublic and SpringProxiedMethodsMustNotBePrivateFinalOrStatic, which make methods with proxy-applied Spring annotations overridable so the annotations take effect, and mark static ones for manual review.
tags: [spring, proxies, async, transactional, recipes, modifiers]
sources:
  - id: openwiki-source-1b48da841f79f97d931935b7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/AsyncMethodsMustBePublic.java
  - id: openwiki-source-e3710d3afc3e133a0ab64a72
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedMethodsMustNotBePrivateFinalOrStatic.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-2bef26374561a8277bb8349b
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SpringProxyTest.java
generated: { by: "claude-code", at: "2026-12-25T21:32:02.665Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-25T21:32:02.665Z
---

# Spring proxy visibility recipes

Spring applies `@Transactional`, `@Async`, `@Cacheable`, method security, retries and metrics through a proxy that overrides
the annotated method. If the method can't be overridden, the annotation is silently ignored: no transaction, no cache, no
security check. A `final` method is worse, because it runs on the proxy instance, whose injected fields are null.

Both recipes are part of `FixSilentSpringProxyBugs` and run before the
[self-invocation recipe](spring-self-invocation-recipe.md). The group's four SonarQube recipes, which make controllers,
configuration classes and entities subclassable and fix `@Transactional`'s rollback rule, run after it; see
[Spring and JPA subclassing and rollback recipes](spring-and-jpa-subclassing-recipes.md).

## AsyncMethodsMustBePublic

Fixes `METHODS_WITH_THE_ASYNC_ANNOTATION_MUST_BE_PUBLIC`.

- **Change:** any method annotated with `org.springframework.scheduling.annotation.Async` that is not `public` is made
  `public`. Package-private, `protected` and `private` all become `public`. Other modifiers are kept, so `private final`
  becomes `public final`; the next recipe removes the `final`.
- **Skipped:** methods declared in an interface, where members are implicitly public and adding the keyword would only add
  noise.

## SpringProxiedMethodsMustNotBePrivateFinalOrStatic

Fixes `SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC`. It applies to methods carrying any annotation in
`SpringProxiedAnnotations.MUST_BE_OVERRIDABLE`. That list covers Spring and Jakarta transactions, caching, `@Async`, Spring
resilience and Spring Retry, Spring Security and Jakarta security, and Micrometer `@Timed`, `@Counted` and `@Observed`.

For each such method, in order:

1. `final` is removed.
2. If the method is `static`, it is **marked, not changed**. Making it an instance method would break every
   `ClassName.method()` caller, so the recipe attaches a `SearchResult` telling the developer to convert it by hand.
3. `private` becomes `public`. `protected` and package-private methods are left as they are, because class-based (CGLIB)
   proxies can override them.

A `private final` method becomes `public`. Methods without a proxied annotation are not touched, even if they are
`private final`.

## Tests

`SpringProxyTest` covers:

- package-private, `protected`, `private final` and already-public `@Async` methods;
- the private, final, `private final` and `protected` cases of the proxied-method recipe;
- the static marker;
- both recipes together with self-invocation, through the `FixSilentSpringProxyBugs` composite.

## Related pages

- [Spring self-invocation recipe](spring-self-invocation-recipe.md)
- [Spring and JPA subclassing and rollback recipes](spring-and-jpa-subclassing-recipes.md)
- [Shared helpers](../architecture/shared-helpers.md)
