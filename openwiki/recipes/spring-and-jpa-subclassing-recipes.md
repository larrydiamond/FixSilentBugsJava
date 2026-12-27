---
type: recipe-family
title: Spring and JPA subclassing and rollback recipes
description: The four SonarQube recipes in FixSilentSpringProxyBugs, RequestMappingMethodsMustNotBePrivate (S3751), ConfigurationClassesMustNotBeFinal (S9021), JpaEntitiesMustNotBeFinal (S8947) and TransactionalMethodsShouldRollBackForCheckedExceptions (S8989); what each changes, what it leaves alone, and how the rollback recipe edits the annotation.
tags: [recipes, spring, jpa, hibernate, transactions, proxies, sonarqube]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-25T21:32:02.665Z
sources:
  - id: openwiki-source-32baeef83a3f6dcaa20de319
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ConfigurationClassesMustNotBeFinal.java
  - id: openwiki-source-d42b5ff56275956ac22f2e82
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/JpaEntitiesMustNotBeFinal.java
  - id: openwiki-source-a67e3909f190b3bc3924a4ee
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RequestMappingMethodsMustNotBePrivate.java
  - id: openwiki-source-37679f4d10748edd2d418db9
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/TransactionalMethodsShouldRollBackForCheckedExceptions.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-a92d6748f9dcc649bf585f45
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SpringAndJpaAnnotationsTest.java
generated: { by: "claude-code", at: "2026-12-25T21:32:02.665Z" }
---

# Spring and JPA subclassing and rollback recipes

Spring and JPA providers add behaviour by generating subclasses: Spring's AOP and CGLIB proxies, and Hibernate's
lazy-loading proxies. Code that blocks subclassing still compiles and often still runs, but the behaviour is silently
lost. Three of these recipes remove what blocks the subclass; the fourth fixes `@Transactional`'s rollback rule. All four
are in `FixSilentSpringProxyBugs`, after the ArchitectureUnitTests visibility and self-invocation recipes, and each returns
its `RSPEC-Snnnn` id as its only tag.

| Recipe | Rule | Change |
|---|---|---|
| `RequestMappingMethodsMustNotBePrivate` | S3751 | Makes private mapping methods `public` |
| `ConfigurationClassesMustNotBeFinal` | S9021 | Removes `final` from configuration classes |
| `JpaEntitiesMustNotBeFinal` | S8947 | Removes `final` from entities and their overridable methods |
| `TransactionalMethodsShouldRollBackForCheckedExceptions` | S8989 | Adds `rollbackFor = Exception.class` |

## RequestMappingMethodsMustNotBePrivate (S3751)

Spring MVC calls a private handler by reflection, so it appears to work. When the controller is proxied, for
`@Transactional`, `@PreAuthorize`, `@Validated` or any other aspect, the proxy cannot override the private method: the call
skips the aspect and runs on the proxy instance, whose injected fields are null.

The recipe makes a private method `public` when it carries `@RequestMapping`, `@GetMapping`, `@PostMapping`,
`@PutMapping`, `@DeleteMapping` or `@PatchMapping`, using `MethodModifiers.setAccess` so other modifiers and formatting stay
as they are (`private static` becomes `public static`). Private methods without a mapping annotation are left alone.

## ConfigurationClassesMustNotBeFinal (S9021)

Spring subclasses every `@Configuration` class with CGLIB, so that one `@Bean` method calling another gets the shared
bean. A `final` class cannot be subclassed and the application fails to start. The recipe removes `final`, through
`ClassModifiers.remove`, from classes annotated with `@Configuration`, `@SpringBootConfiguration` or
`@SpringBootApplication`.

A class whose annotation sets `proxyBeanMethods = false` as a literal is left alone, because Spring does not subclass
it. Other final classes are untouched.

## JpaEntitiesMustNotBeFinal (S8947)

Hibernate loads lazy associations through proxies that subclass the entity. A `final` entity cannot be proxied, so
associations to it are fetched eagerly; a `final` method cannot be overridden, so on a proxy it runs without loading the
entity and reads the proxy's empty fields.

For classes annotated with `jakarta.persistence.Entity` or `javax.persistence.Entity`, the recipe removes `final` from the
class and from methods declared directly in its body, except `private` and `static` methods, which a proxy never
overrides. Final classes that are not entities are left alone.

## TransactionalMethodsShouldRollBackForCheckedExceptions (S8989)

By default Spring rolls a transaction back only for unchecked exceptions. When a `@Transactional` method throws a checked
exception, the work done before the failure is committed, and the caller sees an exception for work that was saved.

**When it applies.** Spring's `org.springframework.transaction.annotation.Transactional` gets `rollbackFor =
Exception.class` when:

- it is on a method whose `throws` clause names a checked exception (a `Throwable` that is neither a `RuntimeException` nor
  an `Error`); or
- it is on a class with a non-private method that declares a checked exception and has no `@Transactional` of its own.

It is left alone when it already sets `rollbackFor`, `rollbackForClassName`, `noRollbackFor` or `noRollbackForClassName`,
or when no method in its scope declares a checked exception.

**How the annotation is edited.** The recipe parses `@Transactional(value = "", rollbackFor = Exception.class)` once
with a `JavaTemplate`, against a small stub of the annotation so that Spring is not needed on the recipe's classpath, and
takes the correctly typed attributes from it. It then appends `rollbackFor` to the annotation's existing arguments, so
other attributes and their formatting are unchanged: `@Transactional` and `@Transactional()` become
`@Transactional(rollbackFor = Exception.class)`, and `propagation = ...` is kept in front. A lone shorthand value, as in
`@Transactional("orders")`, is rewritten as `value = "orders"`, because Java allows the unnamed form only on its own.

**Behaviour change.** This changes what happens at runtime on purpose. Code that relied on a checked exception
committing the transaction needs `noRollbackFor` instead, and the recipe description says so.

## Tests

`SpringAndJpaAnnotationsTest` covers each recipe. For S3751, private `@GetMapping`, `@PostMapping` (also `static`) and
`@RequestMapping` methods become public while a private helper stays. For S9021, final `@Configuration` classes in different
modifier orders, with lite configuration (`proxyBeanMethods = false`) and non-configuration classes left alone. For S8947,
a final entity with final, private final and static final methods, and a final non-entity. For S8989, method-level
annotations with no arguments, empty parentheses, another attribute and a shorthand value; a class-level annotation; and
the cases left alone (unchecked exceptions only, existing rollback rules, private or `@Deprecated`-only methods in an
unannotated class, methods with their own `@Transactional`). `SonarRecipeMetadataTest` checks each tag.

## Related pages

- [Spring proxy visibility recipes](spring-proxy-visibility-recipes.md)
- [Spring self-invocation recipe](spring-self-invocation-recipe.md)
- [Shared helpers](../architecture/shared-helpers.md)
- [Annotation cleanup recipes](annotation-cleanup-recipes.md)
