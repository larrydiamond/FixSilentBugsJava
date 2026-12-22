---
type: workflow
title: Adding or changing a recipe
description: Step-by-step workflow for adding a recipe that fixes a new ArchitectureUnitTests rule, or changing an existing one, covering the recipe class, composite YAML, tests, README and the calm.json decision.
tags: [workflow, recipes, contributing, calm]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-22T00:02:10.492Z
sources:
  - id: openwiki-source-8037e2358a2c4f9b2c722a11
    resource: repo://AGENTS.md
  - id: openwiki-source-5332caa67e8393f94a11deae
    resource: repo://calm.json
  - id: openwiki-source-23775c3de52f3ab95a13cb8b
    resource: repo://README.md
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
generated: { by: "claude-code", at: "2026-12-22T00:02:10.492Z" }
---

# Adding or changing a recipe

Use this when ArchitectureUnitTests gains a rule that reports a silent bug, when one of its existing rules changes, or
when porting a rule from another fixer such as transtator.

## 1. Decide whether the rule should have a recipe, and where

First check that OpenRewrite does not already have the recipe: search the `recipes.csv` catalog in the recipe modules the
BOM pins (rewrite-static-analysis, rewrite-testing-frameworks, rewrite-logging-frameworks, rewrite-third-party). The
README's "transtator rules that OpenRewrite already fixes" table records rules that were skipped for that reason.

A recipe that fixes code which compiles and runs but silently does the wrong thing, with one safe mechanical fix, belongs
in `FixSilentBugs`. A recipe that only tidies code, such as removing a duplicate stack trace or tightening field
modifiers, belongs in `CodeCleanups`, which `FixSilentBugs` deliberately does not run. Design and style rules (layering, naming, legacy collections, JPA coupling) are deliberately out of
scope, and the README lists them. If the fix is only safe in some cases, fix those and mark the rest with a `SearchResult`,
as the static-method and non-bean cases do.

## 2. Write the recipe class

Add a public `Recipe` subclass in `com.ldiamond.fixsilentbugs`, following the [common shape](../architecture/overview.md#common-recipe-shape):

- `getDisplayName` with no trailing period, and `getDescription` explaining the bug, ending with "Fixes
  ArchitectureUnitTests rule `RULE_KEY`." or "Reimplements the transtator rule `RuleName`."
- `getTags` returning the ArchitectureUnitTests rule key(s), or a topic such as `concurrency` or `logging` for other rules.
- `getVisitor` gated by `Preconditions.check(new UsesType<>(...))` or `UsesMethod`, when the pattern involves a specific API.
- If the decision for one file depends on other files (for example, whether any file assigns a public field), extend
  `ScanningRecipe` instead, as `PublicStaticFieldsShouldBeFinal` does, and identify fields with `FieldModifiers.key`.
- Match annotations by fully qualified name. Put shared annotation lists in `SpringProxiedAnnotations` or a similar helper,
  copied from the rule definition so both libraries act on the same methods.
- Edit modifiers with `MethodModifiers` or `FieldModifiers`, so formatting is preserved. See [Shared helpers](../architecture/shared-helpers.md).
- Make the visitor idempotent: running it on its own output must change nothing.

If an existing rule's annotation list changed, update the matching list in `SpringProxiedAnnotations` (or
`OptionalMethodsShouldNotReturnNull.NULLABLE_ANNOTATIONS`, or `JUnit5TestMethods.TEST_ANNOTATIONS`).

## 3. Register it in a composite

Add the recipe's fully qualified name to the right group in
`src/main/resources/META-INF/rewrite/fix-silent-bugs.yml`: a bug-fix group listed under `FixSilentBugs` (or `FixSilentBugs`
itself), or `CodeCleanups`. A new bug-fix group must be added to `FixSilentBugs`'s `recipeList`; nothing else is. Order
within a group matters when one fix enables another. For example, the visibility recipes run before the self-invocation
recipe.

## 4. Test it

Add tests to the matching test class, or create a new `RewriteTest` class, covering:

- the fix itself, marked `@DocumentExample`;
- each exclusion, as a single-argument `java(source)` no-change test;
- marked cases, with the exact marker text;
- the recipe running through its composite, via `recipeFromResources`.

Add any new annotation library as a `testRuntimeOnly` dependency and to the parser classpath. See
[Recipe tests and mutation testing](../testing/recipe-tests.md). `./gradlew build` must pass, including the PIT thresholds;
new code with weak tests can pull the mutation score below the floor.

## 5. Document it

- Add a row to the README's **Recipes** table, mapping the recipe to its rule. Bug fixes go in the first table, under
  their group; cleanups go in the second table, the one introduced as `CodeCleanups`.
- Add a before/after example under **Examples**, matching what the tests show the recipe produces.
- Remove the rule from **Rules that are not fixed automatically** if it was listed there.

## 6. Decide about `calm.json`

Per `AGENTS.md`, adding or editing a single recipe inside an existing group doesn't change the architecture model. Update
`calm.json` when you add or rename a recipe group or family (each family is a `service` node composed into
`fix-silent-bugs-library` and connected from `composite-recipes`), add a rule source (as `transtator` was added), add an external system (a new runtime dependency or
publication target), or change how the pieces connect. Then validate it:

```
npx @finos/calm-cli validate -a calm.json -f pretty
```

## Related pages

- [Architecture overview](../architecture/overview.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
