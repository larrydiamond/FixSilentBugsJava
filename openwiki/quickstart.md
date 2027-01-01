---
type: quickstart
title: Quickstart
description: Orientation for the FixSilentBugsJava OpenRewrite recipe library, covering what it fixes, how to build, run and package it, and which wiki page to read for each kind of task.
tags: [quickstart, overview, openrewrite, navigation]
sources:
  - id: openwiki-source-8037e2358a2c4f9b2c722a11
    resource: repo://AGENTS.md
  - id: openwiki-source-2a9daaac1604f238ef4c63fb
    resource: repo://build.gradle.kts
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
generated: { by: "claude-code", at: "2026-12-30T01:50:47.327Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-30T01:50:47.327Z
---

# Quickstart

FixSilentBugsJava (`com.ldiamond:fixsilentbugsjava`) is a library of OpenRewrite recipes. They automatically fix the silent
bugs reported by [ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests) and by
[SonarQube's Java rules](https://rules.sonarsource.com/java/), and code cleanup rules, where OpenRewrite did not already
have a recipe. A silent bug is in code
that compiles and runs but quietly does the wrong thing:

- JUnit 5 tests that never run, or run once too often;
- Spring proxy annotations (`@Transactional`, `@Async`, `@Cacheable`…) that are ignored, Spring and JPA classes that
  cannot be subclassed, and `@Transactional` that commits on a checked exception;
- `Optional` methods that return null;
- objects shared unsafely between threads (double-checked locking, static `SimpleDateFormat`, `volatile` counters,
  missing or useless `synchronized`);
- error logs in a catch block that lose the exception;
- comparisons and values that are quietly wrong (`compareTo(..) == -1`, `BigDecimal.equals`, `split(".")`, a `new`
  exception with no `throw`).

A separate group of code cleanups removes duplicate `printStackTrace()` calls, tightens field modifiers, and removes
annotations with no effect (`@ResponseBody` in a `@RestController`, Bean Validation constraints on static fields), and
rewrites regular expressions into simpler forms that match the same text (`a{1}`, `[0-9]`, `cat|dog|cat`).

## Build and run

```
./gradlew build                 # compile, recipe tests, JaCoCo, PIT mutation testing (~6 minutes)
./gradlew test                  # recipe tests only
./gradlew pitest                # mutation testing only, report in build/reports/pitest/
./gradlew publishToMavenLocal   # install an unreleased build for another project (releases are on Maven Central)
./gradlew centralBundle         # signed Maven Central Portal upload zip; needs a local GPG key
```

A consumer project activates recipes with the OpenRewrite Gradle or Maven plugin; the README has the exact configuration.
The recipes to activate are:

- **`com.ldiamond.fixsilentbugs.FixSilentBugs`** runs every bug fix.
- **One group:** `FixSilentJUnit5Bugs`, `FixSilentSpringProxyBugs`, `FixSilentConcurrencyBugs` or
  `FixSilentComparisonAndValueBugs`.
- **`CodeCleanups`** runs the cleanups. `FixSilentBugs` does not include it.
- **`SimplifyRegularExpressions`** runs only the regex cleanups. `CodeCleanups` includes it.
- **`RemoveRedundantJavaCode`** runs only the recipes that remove code repeating what Java already implies. `CodeCleanups`
  includes it too.

## Where things are

| Path | Contents |
|---|---|
| `src/main/java/com/ldiamond/fixsilentbugs/` | Recipe classes and package-private helpers |
| `src/main/resources/META-INF/rewrite/fix-silent-bugs.yml` | Composite recipes consumers activate |
| `src/test/java/com/ldiamond/fixsilentbugs/` | `RewriteTest` before/after tests |
| `gradle/libs.versions.toml` | All dependency and plugin versions |
| `calm.json` | FINOS CALM architecture model; `AGENTS.md` says when to update it |
| `.github/workflows/build.yml` | CI build and SonarQube Cloud analysis |

## Task routing

| If you need to… | Read |
|---|---|
| Understand how the library fits together | [Architecture overview](architecture/overview.md) |
| Change how class, method or field modifiers are edited, how fields are identified, which annotations are in scope, or which `String` methods take a regex | [Shared helpers](architecture/shared-helpers.md) |
| Work on the static/private test-method fixes, or competing test annotations | [JUnit 5 recipes](recipes/junit5-recipes.md) |
| Work on `@Async` visibility or private/final/static proxied methods | [Spring proxy visibility recipes](recipes/spring-proxy-visibility-recipes.md) |
| Work on private `@RequestMapping` methods, final `@Configuration` classes or JPA entities, or `@Transactional` rollback for checked exceptions | [Spring and JPA subclassing and rollback recipes](recipes/spring-and-jpa-subclassing-recipes.md) |
| Work on routing self-calls through the proxy | [Spring self-invocation recipe](recipes/spring-self-invocation-recipe.md) |
| Work on `return null` in `Optional` methods | [Optional null recipe](recipes/optional-null-recipe.md) |
| Work on double-checked locking, thread-unsafe static formatters, `volatile` counters, or `synchronized` overrides, accessor pairs, `readObject` and scheduled pool sizes | [Concurrency recipes](recipes/concurrency-recipes.md) |
| Work on exceptions missing from error logs, or duplicate `printStackTrace()` | [Logging recipes](recipes/logging-recipes.md) |
| Work on a SonarQube rule recipe: `compareTo` results, `BigDecimal.equals`, `Set.of` duplicates, regex arguments, case-insensitive non-ASCII regexes, `toString` null, missing `throw`, `nextInt`, π and e | [Comparison and value recipes](recipes/comparison-and-value-recipes.md) |
| Work on `static`/`final` field cleanups, or the scanning recipe | [Field modifier recipes](recipes/field-modifier-recipes.md) |
| Work on removing `@ResponseBody` from `@RestController` or constraints from static fields | [Annotation cleanup recipes](recipes/annotation-cleanup-recipes.md) |
| Work on simplifying regex literals, or the regex parser behind them | [Regex cleanup recipes](recipes/regex-cleanup-recipes.md) |
| Work on removing redundant record members, `permits`, supertypes, `break`s, casts or qualified `this` | [Redundant code recipes](recipes/redundant-code-recipes.md) |
| Add a recipe for a new ArchitectureUnitTests, SonarQube or code cleanup rule | [Adding or changing a recipe](workflows/adding-a-recipe.md) |
| Write or debug a recipe test, or raise the mutation floors | [Recipe tests and mutation testing](testing/recipe-tests.md) |
| Change the build, CI, SonarQube, signing or the Maven Central bundle | [Build, CI and quality analysis](operations/build-and-ci.md) |
