---
type: workflow
title: Adding or changing a recipe
description: Step-by-step workflow for adding a recipe that fixes a new ArchitectureUnitTests, SonarQube Java or code cleanup rule, or changing an existing one, covering the recipe class, composite YAML, tests, README and the calm.json decision.
tags: [workflow, recipes, contributing, calm]
sources:
  - id: openwiki-source-8037e2358a2c4f9b2c722a11
    resource: repo://AGENTS.md
  - id: openwiki-source-5332caa67e8393f94a11deae
    resource: repo://calm.json
  - id: openwiki-source-23775c3de52f3ab95a13cb8b
    resource: repo://README.md
  - id: openwiki-source-4b84f771f39da8553834e2f1
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CompareToResultsShouldNotBeCheckedForSpecificValues.java
  - id: openwiki-source-753609f27196c06f51036e0f
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RegexLiterals.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-73ef383ebe0087a8d499c07c
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SonarRecipeMetadataTest.java
generated: { by: "claude-code", at: "2026-12-30T01:50:47.327Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-30T01:50:47.327Z
---

# Adding or changing a recipe

Use this when ArchitectureUnitTests gains a rule that reports a silent bug, when one of its existing rules changes, or
when adding a recipe for a SonarQube Java rule or a code cleanup rule.

## 1. Decide whether the rule should have a recipe, and where

First check that OpenRewrite does not already have the recipe: search the `recipes.csv` catalog in the recipe modules the
BOM pins (rewrite-static-analysis, rewrite-testing-frameworks, rewrite-logging-frameworks, rewrite-third-party). For a SonarQube
rule, also check that no Moderne recipe exists for it. The README's "Code cleanup rules that OpenRewrite already fixes" table records rules that were skipped for that reason.

A recipe that fixes code which compiles and runs but silently does the wrong thing, with one safe mechanical fix, belongs
in `FixSilentBugs`. A recipe that only tidies code, such as removing a duplicate stack trace or tightening field
modifiers, belongs in `CodeCleanups`, which `FixSilentBugs` deliberately does not run. Design and style rules (layering, naming, legacy collections, JPA coupling) are deliberately out of
scope, and the README lists them. If the fix is only safe in some cases, fix those and mark the rest with a `SearchResult`,
as the static-method and non-bean cases do.

A SonarQube rule's fix usually changes behaviour, to what the code evidently meant: `compareTo(..) == 0` instead of
`BigDecimal.equals`, a missing `throw`. That is acceptable in `FixSilentBugs` when the old behaviour can only be a bug.
Leave alone every input where the new behaviour could be worse, as `RandomIntegersShouldUseNextInt` does for bounds that
could be zero, and say in the README what changes. See [Comparison and value recipes](../recipes/comparison-and-value-recipes.md).

## 2. Write the recipe class

Add a public `Recipe` subclass in `com.ldiamond.fixsilentbugs`, following the [common shape](../architecture/overview.md#common-recipe-shape):

- `getDisplayName` with no trailing period, and `getDescription` explaining the bug, ending, for an
  ArchitectureUnitTests rule, with "Fixes ArchitectureUnitTests rule `RULE_KEY`."
- `getTags` returning the ArchitectureUnitTests rule key(s), the SonarQube rule id as `RSPEC-Snnnn`, or a topic such as
  `concurrency` or `logging` for code cleanup rules. A SonarQube recipe returns exactly one tag, its RSPEC id, and its
  description ends with a full stop; `SonarRecipeMetadataTest` checks both.
- `getVisitor` gated by `Preconditions.check(new UsesType<>(...))` or `UsesMethod`, when the pattern involves a specific API.
- If the decision for one file depends on other files (for example, whether any file assigns a public field), extend
  `ScanningRecipe` instead, as `PublicStaticFieldsShouldBeFinal` does, and identify fields with `FieldModifiers.key`.
- Match annotations by fully qualified name. Put shared annotation lists in `SpringProxiedAnnotations` or a similar helper,
  copied from the rule definition so both libraries act on the same methods.
- Edit modifiers with `ClassModifiers`, `MethodModifiers` or `FieldModifiers`, so formatting is preserved. Remove an
  annotation with OpenRewrite's `RemoveAnnotationVisitor` and call `maybeRemoveImport`, as the annotation cleanups do. See [Shared helpers](../architecture/shared-helpers.md).
- Use `Enclosing` to find the method a `return` belongs to, and `RegexArguments` for `String` methods that take a regular
  expression.
- For a recipe that rewrites regex literals into an equivalent form, extend `RegexLiterals` and implement only `rewrite`
  on the parsed `Regex`; the base class finds the calls, reads the flags and checks that the result compiles. See
  [Regex cleanup recipes](../recipes/regex-cleanup-recipes.md#adding-a-regex-recipe).
- Make the visitor idempotent: running it on its own output must change nothing.

If an existing rule's annotation list changed, update the matching list in `SpringProxiedAnnotations` (or
`OptionalMethodsShouldNotReturnNull.NULLABLE_ANNOTATIONS`, or `JUnit5TestMethods.TEST_ANNOTATIONS`).

## 3. Register it in a composite

Add the recipe's fully qualified name to the right group in
`src/main/resources/META-INF/rewrite/fix-silent-bugs.yml`: a bug-fix group listed under `FixSilentBugs` (or `FixSilentBugs`
itself), or `CodeCleanups`. A regex cleanup goes in `SimplifyRegularExpressions`, and a recipe that removes code
repeating what Java already implies goes in `RemoveRedundantJavaCode`; `CodeCleanups` runs both. A new bug-fix
group must be added to `FixSilentBugs`'s `recipeList`; nothing else is. Order
within a group matters when one fix enables another. For example, the visibility recipes run before the self-invocation
recipe.

## 4. Test it

Add tests to the matching test class, or create a new `RewriteTest` class, covering:

- the fix itself, marked `@DocumentExample`;
- each exclusion, as a single-argument `java(source)` no-change test;
- marked cases, with the exact marker text;
- the recipe running through its composite, via `recipeFromResources`.

For a SonarQube recipe, also add an `Arguments.of(new MyRecipe(), "RSPEC-Snnnn")` row to
`SonarRecipeMetadataTest.recipes()`; the test only checks the recipes listed there.

Add any new annotation library as a `testRuntimeOnly` dependency and to the parser classpath. See
[Recipe tests and mutation testing](../testing/recipe-tests.md). `./gradlew build` must pass, including the PIT thresholds;
new code with weak tests can pull the mutation score below the floor.

## 5. Document it

- Add a row to the README's **Recipes** table, with columns Recipe, What it does, and Fixes rule. The last column names
  the rule: an ArchitectureUnitTests key, `Sonar Snnnn`, or, for a code cleanup rule, a short description of the problem
  it fixes, such as "Double-checked locking without `volatile` lets another thread see a half-built object". Bug fixes go in the first table, under their group; cleanups go in the second table, the one introduced as `CodeCleanups`.
- Add a before/after example under **Examples**, matching what the tests show the recipe produces.
- Remove the rule from **Rules that are not fixed automatically** if it was listed there.

## 6. Decide about `calm.json`

Per `AGENTS.md`, adding or editing a single recipe inside an existing group doesn't change the architecture model. Update
`calm.json` when you add or rename a recipe group or family (each family is a `service` node composed into
`fix-silent-bugs-library` and connected from `composite-recipes`), add an external system (a new runtime dependency or
publication target), or change how the pieces connect. Then validate it:

```
npx @finos/calm-cli validate -a calm.json -f pretty
```

## Related pages

- [Architecture overview](../architecture/overview.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
- [Comparison and value recipes](../recipes/comparison-and-value-recipes.md)
- [Regex cleanup recipes](../recipes/regex-cleanup-recipes.md)
