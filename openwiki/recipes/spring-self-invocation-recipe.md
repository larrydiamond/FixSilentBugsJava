---
type: recipe
title: Spring self-invocation recipe
description: SpringProxiedMethodsShouldNotBeCalledInsideSameClass, which finds calls that bypass a Spring bean's proxy and routes them through a lazily injected self reference, or marks them when the class is not recognisably a bean.
tags: [spring, proxies, self-invocation, transactional, recipes, dependency-injection]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-20T20:21:57.629Z
sources:
  - id: openwiki-source-e0ad7208c0ba6e12ef0facf5
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedMethodsShouldNotBeCalledInsideSameClass.java
  - id: openwiki-source-2bef26374561a8277bb8349b
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SpringProxyTest.java
generated: { by: "claude-code", at: "2026-12-20T20:21:57.629Z" }
---

# Spring self-invocation recipe

Calling `place()` or `this.place()` from another method of the same bean never reaches the Spring proxy. So
`@Transactional`, `@Cacheable`, `@CachePut`, `@CacheEvict`, `@Caching`, `@Async`, `@PreAuthorize`, `@PostAuthorize` or
`@Secured` on `place()` silently does nothing. `SpringProxiedMethodsShouldNotBeCalledInsideSameClass` fixes
ArchitectureUnitTests rule `SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS`. It is the last recipe in
`FixSilentSpringProxyBugs`, and the only recipe in the library that adds members to a class.

## The fix

The bean gets a reference to its own proxy, and the proxy-bypassing calls go through it:

```java
private OrderService self;

@Autowired
void setSelf(@Lazy OrderService self) {
    this.self = self;
}
```

- **Setter injection** rather than field injection, so the fix doesn't trip ArchitectureUnitTests'
  `ARCHUNIT_NO_CLASSES_SHOULD_USE_FIELD_INJECTION`. The ArchitectureUnitTests self-invocation rule accepts calls made through
  any field typed as the owner class.
- **`@Lazy`** makes Spring inject a lazy-resolution proxy, avoiding a circular-reference failure at startup, which Spring Boot
  2.6+ forbids by default.
- **Reuse:** if the class already has a single-variable instance field of its own type annotated with `@Autowired`,
  `@Inject` or `@Resource` (jakarta or javax), that field is used and nothing is added.
- **Naming:** the new field is `self`, or `self2`, `self3` and so on when the name or its setter appears anywhere in the
  class as an identifier. That way a local variable or parameter called `self` can't shadow the field.
- **Placement:** the field becomes the first member and the setter the second, separated by blank lines.
- **Generic classes:** the class's type parameters are added to the field type, for example `Repo<T>`.

## Control flow

`visitClassDeclaration` processes nested classes first (via `super`), then handles each class declaration in up to three
passes with an internal `SelfCallVisitor`. Interfaces, enums and records are skipped.

1. **FIND:** detect whether any qualifying call exists. If none, the class is returned unchanged.
2. **MARK:** if the class is not a Spring bean, attach a `SearchResult` to each qualifying call and stop. A self reference
   that is never injected would be null, and the rewritten call would throw.
3. **REWRITE:** otherwise find or add the self reference, then set each qualifying call's receiver to it.

A class counts as a bean when it carries `@Component`, `@Service`, `@Repository`, `@Controller`, `@RestController` or
`@Configuration`, directly or through meta-annotations, which are followed recursively. Beans declared only through
`@Bean` methods are not recognised and get the marker.

### Which calls qualify

A method invocation is rewritten only when all of these hold:

- The receiver is absent or `this`; calls through another reference already go through a proxy.
- The target method is declared in this class, is not static, and carries an annotation in
  `SpringProxiedAnnotations.SELF_INVOCATION`.
- The calling method is an instance method declared directly in this class: not a constructor, not static, and not annotated
  `@PostConstruct` or `@PreDestroy` (jakarta or javax). The self reference can't be used safely before the bean is fully
  initialised.
- Calls inside anonymous classes are excluded because their enclosing method belongs to the anonymous type. Calls inside
  lambdas in an eligible method are included. Field initialisers and initializer blocks have no enclosing method and are
  excluded.

## Implementation notes

- The member templates are parsed against small built-in stub sources for `@Autowired` and `@Lazy`, so the recipe needs no
  Spring jars on its own classpath. The real types come from the consumer's classpath when the recipe runs.
- The new identifier carries the field's attributed type, taken from the inserted declaration, so the result passes
  OpenRewrite's type validation.

## Runtime caveat

Injecting the class's own type requires class-based (CGLIB) proxies, which Spring Boot uses by default. With
`spring.aop.proxy-target-class=false` and a bean that implements an interface, the proxy is a JDK proxy that isn't
assignable to the class, and resolution fails at first use. In that setup, change the reference to the interface type.

## Tests

`SpringProxyTest` covers:

- rewriting unqualified, `this.` and in-lambda calls;
- reusing an injected self field;
- choosing `self2` when `self` is taken;
- the constructor, static, external-receiver and anonymous-class exclusions;
- the marker for a non-bean class;
- `@RestController` recognised through meta-annotations;
- the whole `FixSilentSpringProxyBugs` composite.

## Related pages

- [Spring proxy visibility recipes](spring-proxy-visibility-recipes.md)
- [Architecture overview](../architecture/overview.md)
