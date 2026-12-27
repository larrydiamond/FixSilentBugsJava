---
type: component
title: "Shared helpers: modifiers and annotation lists"
description: The package-private helpers every recipe builds on, MethodModifiers and FieldModifiers for formatting-preserving modifier edits and field identity, JUnit5TestMethods and SpringProxiedAnnotations for the annotation lists that decide which methods a recipe touches, and Enclosing and RegexArguments for the method a return belongs to and the String methods that take a regular expression.
tags: [helpers, modifiers, annotations, formatting]
sources:
  - id: openwiki-source-695b98fea8ae18b5581d8299
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ClassModifiers.java
  - id: openwiki-source-90d10a895cca380a2427ca0d
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/Enclosing.java
  - id: openwiki-source-b432defe371e74be24834458
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/FieldModifiers.java
  - id: openwiki-source-dc0f08e3659583411aa091ca
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/JUnit5TestMethods.java
  - id: openwiki-source-695652fcf188012b8d860921
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/MethodModifiers.java
  - id: openwiki-source-aa6f3e6ca230c76384877a37
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RegexArguments.java
  - id: openwiki-source-3aaa04a237e99937b04605db
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SpringProxiedAnnotations.java
generated: { by: "claude-code", at: "2026-12-25T21:32:02.665Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-25T21:32:02.665Z
---

# Shared helpers: modifiers, annotation lists and call context

Seven package-private classes hold the logic the recipes share. None is a recipe; consumers never see them.

## MethodModifiers

`MethodModifiers` edits a method's modifiers in the OpenRewrite syntax tree without disturbing the surrounding formatting.
OpenRewrite keeps whitespace in each element's *prefix*, so naively deleting the first modifier would also delete the
newline and indentation in front of it. The helper moves that prefix to whatever now comes first.

| Method | Behavior |
|---|---|
| `hasAnyAnnotation(method, types)` | True when a leading annotation or an annotation attached to a modifier (for example `public @Transactional void`) has one of the fully qualified types |
| `remove(method, type)` | Removes one modifier. If it was first, its prefix goes to the next modifier or, when none remains, to the type parameters, the return type, or (for a constructor) the name |
| `add(method, type)` | Inserts a modifier at its conventional position, using the same order as `FieldModifiers`, so `public final` becomes `public final synchronized`. When it goes first it takes over the old leading whitespace. Returns the method unchanged if the modifier is already present. The synchronization recipes use it to add `synchronized` |
| `setAccess(method, access)` | Replaces an existing `public`/`protected`/`private` keyword in place. For a package-private method it inserts the keyword in front of all other modifiers, taking over the old leading whitespace. `null` means package-private, which removes the access modifier |

Invariants:

- A modifier that carries annotations of its own is never removed, so an edit can't silently drop an annotation. The method is
  returned unchanged instead.
- `setAccess` is idempotent: if the method already has the requested access level it is returned as is, which keeps
  OpenRewrite's "changes in only one cycle" check satisfied.

## ClassModifiers

`ClassModifiers` is the class-declaration counterpart, written for the SonarQube recipes that act on Spring, JPA and
controller classes.

| Method | Behavior |
|---|---|
| `annotations(classDecl)` / `hasAnyAnnotation(classDecl, types)` | The class's leading annotations plus those attached to its modifiers, and whether one has a given fully qualified type |
| `remove(classDecl, type)` | Removes one modifier, such as `final`. If it was first, its prefix goes to the next modifier or, when none remains, to the `class` keyword. A modifier carrying its own annotations is left alone, as in `MethodModifiers` |
| `booleanAttribute(annotation, name)` | The value of an attribute written as a `boolean` literal, such as `proxyBeanMethods = false`; `null` when it is absent or not a literal, so a constant or expression is treated as unknown |

## FieldModifiers

`FieldModifiers` does for field declarations (`J.VariableDeclarations`) what `MethodModifiers` does for methods, and also
gives the field recipes a common way to identify a field.

| Method | Behavior |
|---|---|
| `add(field, type)` | Inserts a modifier at its conventional position (`public protected private abstract static final transient volatile ...`), so `private final` becomes `private static final` and `private static` becomes `private static volatile`. When the new modifier goes first it takes over the old leading whitespace, from the first modifier or, when there is none, from the type. Returns the field unchanged if the modifier is already present |
| `hasAnnotations(field)` | True when the declaration or any of its modifiers carries an annotation. The field recipes skip annotated fields, because a framework may set or read them reflectively |
| `fieldOf(expression)` | The field an expression reads, for `name` or `this.name`/`Type.name`, using type attribution; null for local variables and parameters, whose owner is a method rather than a class |
| `rank(type)` | A modifier's position in the canonical order; `MethodModifiers.add` shares it so methods and fields order modifiers the same way |
| `key(variable)` | `fully.qualified.Owner#name`, a string that identifies a field across files. Recipes collect these keys in a first pass (fields to convert, fields that are assigned) and compare them in a second |

Keys rather than `JavaType.Variable` objects are compared because the same field is attributed separately in every file and
on every reference, so object identity cannot be relied on.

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

## Enclosing

`Enclosing.method(cursor)` returns the method declaration whose body directly holds the cursor's tree. It returns `null`
when the tree is outside any method, or when a lambda, a class declaration or an anonymous class (`J.NewClass`) comes
first on the way up: a `return` there returns from that, not from the method. `CompareToShouldNotReturnIntegerMinValue`
and `ToStringShouldNotReturnNull` use it, so they only change the method's own `return` statements.

`Enclosing.isMethod(method, name, returnType, parameterCount)` checks a declaration's name, primitive return type and
number of parameters, which is how `CompareToShouldNotReturnIntegerMinValue` recognises `int compareTo(T)` and
`int compare(T, T)` without resolving the `Comparable` or `Comparator` it implements.

## RegexArguments

`RegexArguments.takesRegex(invocation)` matches the `String` methods whose first argument is a regular expression even
though it reads like plain text: `split(String)`, `split(String, int)`, `replaceAll` and `replaceFirst`. `replace` and
`contains` take plain text, so they are not in the list. `escapedLiteral(literal, text)` returns a copy of a string
literal holding `"\\" + text`, updating both its value and its source so the printed code is `"\\."` or `"\\|"`.
`BareDotShouldNotBeUsedAsRegex` and `PipeAndFileSeparatorShouldBeQuotedInRegex` share both, so they always agree on which
calls are regular expressions.

## Related pages

- [Architecture overview](overview.md)
- [JUnit 5 recipes](../recipes/junit5-recipes.md)
- [Spring proxy visibility recipes](../recipes/spring-proxy-visibility-recipes.md)
- [Concurrency recipes](../recipes/concurrency-recipes.md)
- [Spring and JPA subclassing and rollback recipes](../recipes/spring-and-jpa-subclassing-recipes.md)
- [Annotation cleanup recipes](../recipes/annotation-cleanup-recipes.md)
- [Field modifier recipes](../recipes/field-modifier-recipes.md)
- [Comparison and value recipes](../recipes/comparison-and-value-recipes.md)
