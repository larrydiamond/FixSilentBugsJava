---
type: quickstart
title: Quickstart
description: Orientation for the FixSilentBugsJava OpenRewrite recipe library, covering what it fixes, how to build and run it, and which wiki page to read for each kind of task.
tags: [quickstart, overview, openrewrite, navigation]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-20T20:21:57.629Z
sources:
  - id: openwiki-source-8037e2358a2c4f9b2c722a11
    resource: repo://AGENTS.md
  - id: openwiki-source-2a9daaac1604f238ef4c63fb
    resource: repo://build.gradle.kts
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
generated: { by: "claude-code", at: "2026-12-20T20:21:57.629Z" }
---

# Quickstart

FixSilentBugsJava (`com.ldiamond:fixsilentbugsjava`) is a library of OpenRewrite recipes that automatically fix the silent
bugs reported by [ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests). These are bugs in code that
compiles and runs but quietly does the wrong thing:

- JUnit 5 tests that never run;
- Spring proxy annotations (`@Transactional`, `@Async`, `@Cacheable`…) that are ignored;
- `Optional` methods that return null.

## Build and run

```
./gradlew build                 # compile, recipe tests, JaCoCo, PIT mutation testing (~1 minute)
./gradlew test                  # recipe tests only
./gradlew pitest                # mutation testing only, report in build/reports/pitest/
./gradlew publishToMavenLocal   # install for use by another project (not on Maven Central yet)
```

A consumer project activates `com.ldiamond.fixsilentbugs.FixSilentBugs`, or one of the groups `FixSilentJUnit5Bugs` and
`FixSilentSpringProxyBugs`, with the OpenRewrite Gradle or Maven plugin. The README has the exact configuration.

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
| Change how modifiers are edited, or which annotations are in scope | [Shared helpers](architecture/shared-helpers.md) |
| Work on the static/private test-method fixes | [JUnit 5 recipes](recipes/junit5-recipes.md) |
| Work on `@Async` visibility or private/final/static proxied methods | [Spring proxy visibility recipes](recipes/spring-proxy-visibility-recipes.md) |
| Work on routing self-calls through the proxy | [Spring self-invocation recipe](recipes/spring-self-invocation-recipe.md) |
| Work on `return null` in `Optional` methods | [Optional null recipe](recipes/optional-null-recipe.md) |
| Add a recipe for a new ArchitectureUnitTests rule | [Adding or changing a recipe](workflows/adding-a-recipe.md) |
| Write or debug a recipe test, or raise the mutation floors | [Recipe tests and mutation testing](testing/recipe-tests.md) |
| Change the build, CI, SonarQube or publishing | [Build, CI and quality analysis](operations/build-and-ci.md) |
