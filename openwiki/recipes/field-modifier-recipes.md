---
type: recipe-family
title: Field modifier recipes
description: FinalFieldsWithConstantValuesShouldBeStatic and the scanning recipe PublicStaticFieldsShouldBeFinal, which reimplement transtator's PrivateFinalStaticToo as two cleanups in the CodeCleanups composite; their constant and assignment analysis, exclusions, and the API compatibility caveat.
tags: [recipes, fields, modifiers, transtator, cleanup, scanning-recipe]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-22T00:02:10.492Z
sources:
  - id: openwiki-source-e580a67123f0cbe4fa6dfbdd
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/FinalFieldsWithConstantValuesShouldBeStatic.java
  - id: openwiki-source-0ed0fa73051bc05d91b7b36d
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/PublicStaticFieldsShouldBeFinal.java
  - id: openwiki-source-70f49c2a21d606ac4b6badd5
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/FieldModifiersTest.java
generated: { by: "claude-code", at: "2026-12-22T00:02:10.492Z" }
---

# Field modifier recipes

transtator's `PrivateFinalStaticToo` did two unrelated things: add `static` to `private`/`public final` instance fields, and add
`final` to `public static` fields. Here they are two recipes, both in the `CodeCleanups` composite and not in `FixSilentBugs`,
because neither fixes code that silently misbehaves. Both add their modifier with `FieldModifiers.add`, so it lands in
conventional order.

transtator applied both changes to every matching field. That breaks compilation whenever the field is set in a constructor
or reassigned elsewhere, so both recipes here only act when the change is provably safe.

## FinalFieldsWithConstantValuesShouldBeStatic

Adds `static` to a `final` instance field when every instance would hold the same value anyway:
`private final int maxRetries = 3;` becomes `private static final int maxRetries = 3;`. Any access level qualifies, since
`this.FIELD` and `other.FIELD` still compile when the field is static.

A declaration qualifies only when:

- its type is a primitive or `String`;
- every variable in it has an initializer built only from non-null literals combined with unary operators (`-`, `+`, `~`,
  `!`), binary operators and parentheses. This is a deliberately small subset of Java's constant expressions: it never
  accepts something that is not constant, though it misses some that are, such as references to other constants;
- it has no annotations;
- it is declared directly in a class or enum body, not an interface, record or local scope;
- the class is not `Serializable`, whose serialized form would lose the instance field.

Names are not changed to `UPPER_CASE`.

## PublicStaticFieldsShouldBeFinal

Adds `final` to a `public static` field that nothing in the repository assigns, closing a global variable any code could
overwrite.

This is the library's only `ScanningRecipe`. A public field can be assigned from any file, so a per-file visitor cannot
decide safely.

1. **Scan.** Every source file is visited first. Each field that is the target of an assignment (`=`), a compound
   assignment (`+=` and the rest) or an increment or decrement is recorded by its `FieldModifiers.key`.
2. **Edit.** A declaration gets `final` when it is `public` and `static`, not already `final`, and not `volatile` (Java
   forbids `final volatile`). It must also have no annotations, sit directly in a class or enum body, and every variable
   must have an initializer and be absent from the recorded set.

Assigning an element of an array field, or calling a method on a collection field, does not count as reassigning the field,
so `public static List<String> ITEMS = new ArrayList<>()` still becomes `final`.

**Compatibility.** Code outside the repository, such as the consumers of a published library, can no longer assign the
field. That is a source and binary incompatible change for them, which the recipe description states.

## Tests

`FieldModifiersTest` covers both recipes:

- **Positive cases:** the transtator example, several variables in one declaration, and the supported operators.
- **Cases left alone:** fields set in the constructor, non-literal initializers, a `null` initializer, a mixed declaration,
  annotated fields, already-static fields, `Serializable` classes and interfaces.
- **Scanning recipe:** a second source file assigns one field, and that field is left non-final. Increment and compound
  assignment are covered too.
- **Composite:** the `CodeCleanups` composite loaded from YAML.

## Related pages

- [Shared helpers](../architecture/shared-helpers.md)
- [Architecture overview](../architecture/overview.md)
- [Adding or changing a recipe](../workflows/adding-a-recipe.md)
