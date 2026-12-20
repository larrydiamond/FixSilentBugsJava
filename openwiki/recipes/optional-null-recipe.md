---
type: recipe
title: Optional null recipe
description: OptionalMethodsShouldNotReturnNull, which replaces return null with Optional.empty() in methods returning java.util.Optional and removes the jakarta, javax, JSpecify or Spring @Nullable that advertised it.
tags: [optional, nullability, recipes, nullable]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-20T20:21:57.629Z
sources:
  - id: openwiki-source-9fbec1bb4fee77580e9649e9
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/OptionalMethodsShouldNotReturnNull.java
  - id: openwiki-source-f3c74631132429fc19fdc6ae
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/OptionalMethodsShouldNotReturnNullTest.java
generated: { by: "claude-code", at: "2026-12-20T20:21:57.629Z" }
---

# Optional null recipe

A method that returns `Optional` promises callers they never need a null check. Returning `null` breaks that promise, and the
`NullPointerException` surfaces far from its cause. ArchitectureUnitTests reports a `@Nullable` on such a method through four
rules, one per annotation family: `OPTIONAL_NOT_NULLABLE` (jakarta), `_JAVAX`, `_JSPECIFY` and `_SPRING`.
`OptionalMethodsShouldNotReturnNull` fixes all four, and the top-level `FixSilentBugs` composite runs it directly.

## Behavior

The visitor only runs in files that use `java.util.Optional`. A method is in scope when its return type is
`java.util.Optional`; the check uses the method's type attribution and falls back to the return type expression.
`OptionalInt` and the other primitive optionals are not covered.

In each in-scope method the recipe:

1. **Removes `@Nullable`** for each of `jakarta.annotation`, `javax.annotation`, `org.jspecify.annotations` and
   `org.springframework.lang`. It uses OpenRewrite's `RemoveAnnotationVisitor`, which handles both declaration position
   (`@Nullable` above the method) and JSpecify's type-use position (`public @Nullable Optional<T>`). The import is removed
   when no longer used.
2. **Replaces `return null`** with `return Optional.empty()` via a `JavaTemplate`, adding the `java.util.Optional` import if
   needed. When the import is added, OpenRewrite also shortens a fully qualified `java.util.Optional` return type in that
   file.

The recipe acts even when no `@Nullable` is present, because returning null from an `Optional` method is a bug regardless of
the annotation.

### Scoping of `return null`

A `return` belongs to the nearest enclosing method, lambda or class. The recipe walks up the cursor to the first of those and
only rewrites when it is a method returning `Optional`. A `null` returned from a lambda or from a method of an anonymous
class inside an `Optional` method is therefore left alone. Methods that return other types keep their `return null` and their
`@Nullable`.

## Tests

`OptionalMethodsShouldNotReturnNullTest` covers:

- each annotation family, including JSpecify in both positions;
- a fully qualified `Optional` with no annotation;
- the lambda, anonymous-class and non-`Optional` exclusions;
- the recipe running through `FixSilentBugs`.

## Related pages

- [Architecture overview](../architecture/overview.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
