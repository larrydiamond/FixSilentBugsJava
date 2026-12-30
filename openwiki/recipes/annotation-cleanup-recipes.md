---
type: recipe-family
title: Annotation cleanup recipes
description: RemoveResponseBodyInRestController (SonarQube S6837) and BeanValidationConstraintsShouldNotBeOnStaticFields (S8954), the CodeCleanups recipes that remove annotations with no effect where they are written.
tags: [recipes, annotations, spring, bean-validation, cleanup, sonarqube]
sources:
  - id: openwiki-source-aa917c379db25ec3b522487e
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/BeanValidationConstraintsShouldNotBeOnStaticFields.java
  - id: openwiki-source-aece19a9496e4ee1a492b14b
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RemoveResponseBodyInRestController.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-a92d6748f9dcc649bf585f45
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SpringAndJpaAnnotationsTest.java
generated: { by: "claude-code", at: "2026-12-30T01:50:47.327Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-30T01:50:47.327Z
---

# Annotation cleanup recipes

Two SonarQube recipes remove annotations that do nothing where they are written. Neither changes what the code does at
runtime, so both belong to `CodeCleanups` rather than `FixSilentBugs`: a consumer runs them only by activating
`CodeCleanups` (or the recipe by name). Each returns its rule as its only tag, `RSPEC-S6837` and `RSPEC-S8954`.

## RemoveResponseBodyInRestController (S6837)

`@RestController` is `@Controller` plus `@ResponseBody` on every handler, so `@ResponseBody` on the class or one of its
methods repeats it. When a class carries `org.springframework.web.bind.annotation.RestController`, the recipe runs
OpenRewrite's `RemoveAnnotationVisitor` for `@ResponseBody` over that class and removes the import if nothing else uses
it.

- A plain `@Controller` keeps its `@ResponseBody`, which there is what makes a handler return a body.
- The removal runs over the whole class declaration, so a nested class inside a `@RestController` also loses its
  `@ResponseBody`.
- The recipe matches the annotation by fully qualified type, so a project's own `RestController` is not affected.

## BeanValidationConstraintsShouldNotBeOnStaticFields (S8954)

Bean Validation validates an object's fields, and a static field belongs to no object, so `@NotNull` on one is never
checked. It reads as a guarantee that does not hold. For each `static` field, the recipe removes the leading
annotations that are Bean Validation constraints:

- every annotation in `jakarta.validation.constraints`, `javax.validation.constraints` or
  `org.hibernate.validator.constraints`;
- `@Valid`, from `jakarta.validation` or `javax.validation`.

Other annotations on the field, such as `@Deprecated`, stay, and constraints on instance fields are untouched. Imports
that become unused are removed. Only leading annotations are examined, so an annotation written between modifiers
(`static @NotNull String`) is left alone.

## Tests

`SpringAndJpaAnnotationsTest` covers both: `redundantResponseBodyIsRemoved` and `keepsResponseBodyInPlainControllers` for
S6837, and `constraintsAreRemovedFromStaticFields` (the documented example) for S8954. `SonarRecipeMetadataTest` checks
each recipe's single RSPEC tag.

## Related pages

- [Field modifier recipes](field-modifier-recipes.md), [Regex cleanup recipes](regex-cleanup-recipes.md) and
  [Redundant code recipes](redundant-code-recipes.md), the other `CodeCleanups` recipes
- [Logging recipes](logging-recipes.md)
- [Spring and JPA subclassing and rollback recipes](spring-and-jpa-subclassing-recipes.md)
- [Shared helpers](../architecture/shared-helpers.md)
