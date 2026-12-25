---
type: operations
title: Build, CI and quality analysis
description: How the Gradle build compiles, tests, gates and publishes the recipe library, and how the GitHub Actions workflow runs it and reports to SonarQube Cloud.
tags: [build, gradle, ci, github-actions, sonarqube, publishing]
sources:
  - id: openwiki-source-7a80b79a6fb3618cbfab08a2
    resource: repo://.github/workflows/build.yml
  - id: openwiki-source-2a9daaac1604f238ef4c63fb
    resource: repo://build.gradle.kts
  - id: openwiki-source-23775c3de52f3ab95a13cb8b
    resource: repo://README.md
  - id: openwiki-source-e620d7484b72a53c7fa812cd
    resource: repo://settings.gradle.kts
generated: { by: "claude-code", at: "2026-12-25T21:32:02.665Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-25T21:32:02.665Z
---

# Build, CI and quality analysis

## Gradle build

The build is a single-project Gradle Kotlin DSL build (`build.gradle.kts`) run through the checked-in wrapper.

- **Toolchain:** Java 17 via a Gradle toolchain, so the published bytecode runs on Java 17 and later. The foojay resolver
  plugin in `settings.gradle.kts` downloads a JDK 17 when the machine has none.
- **Versions:** every dependency and plugin version is in the version catalog `gradle/libs.versions.toml`, referenced as
  `libs.*`. Avoid hardcoding versions in the build script; SonarQube flags it.
- **Dependencies:**
  - The OpenRewrite recipe BOM pins `rewrite-java`.
  - The Java 17, 21 and 25 parsers are runtime dependencies, so the recipes can parse sources whichever of those JDKs the
    consumer's build runs on.
  - JSpecify is compile-only.
  - Spring, Jakarta Annotations, Jakarta Persistence, Jakarta Validation, JSR-305, JSpecify, SLF4J and Log4j 2 API jars are
    `testRuntimeOnly`. They exist only so the test
    parser can type-attribute the sample sources, and must never reach the recipe's runtime classpath.
- **Compiler:** `-Xlint:all` with processing and serial warnings excluded; the build is expected to compile warning-free.

### Quality gates in `build`

`./gradlew build` runs, in order of the `check` lifecycle:

1. The recipe tests (`test`), followed by the JaCoCo XML report that SonarQube reads.
2. PIT mutation testing (`pitest`), wired into `check`. The build fails below 77% mutation score, 88% line coverage or 83%
   test strength. The floors sit under the measured figures (mutation score 88%, line coverage 95%, test strength 92%, recorded in a
   comment in `build.gradle.kts`) and should be raised as tests improve. Reports go to `build/reports/pitest/`. PIT runs
   more than a thousand mutations, so a full local build takes about six minutes.

See [Recipe tests and mutation testing](../testing/recipe-tests.md).

### Publishing

`maven-publish` defines one publication, `mavenJava`, with sources and javadoc jars. Its POM carries everything Maven Central
requires: name, description, URL, the Apache 2.0 licence, developer and SCM details.

The library is published on Maven Central as `com.ldiamond:fixsilentbugsjava`, and consumers resolve it from there. The
build version is `3.0.0`, set in `build.gradle.kts` and repeated in the README's Gradle and Maven snippets.
`./gradlew publishToMavenLocal` installs a build into `~/.m2` for trying unreleased changes in a consumer build that adds
`mavenLocal()`. For a release the build prepares a Central Portal bundle rather than publishing directly:

1. The only remote repository, `centralStaging`, is a directory, `build/central-staging`, which is deleted before each
   publish so an old version never ends up in the bundle.
2. The `signing` plugin signs every file of the publication with the local `gpg` command and its default key
   (`signing.gnupg.keyName` in `~/.gradle/gradle.properties` selects another). Central rejects unsigned files, so without a
   secret key the task fails at `signMavenJavaPublication`.
3. `./gradlew centralBundle` publishes to that directory and zips it, without `maven-metadata` files, into
   `build/distributions/fixsilentbugsjava-<version>-bundle.zip`. Gradle writes the `.md5`, `.sha1`, `.sha256` and `.sha512`
   checksums alongside each file.
4. The maintainer uploads the zip at the Central Portal ("Publish Component") and publishes it there. The `com.ldiamond`
   namespace is already verified, since ArchitectureUnitTests is published under it.

The build holds no Central credentials, and CI does not publish. `./gradlew build` never signs, so it works without a key.

## GitHub Actions

`.github/workflows/build.yml` has one job, run on pushes to `main` and on pull requests. It checks out with full history,
sets up Zulu JDK 17 and Gradle, caches `~/.sonar/cache`, and runs `./gradlew build sonar`, so CI enforces the same test and
mutation gates as a local build.

All actions are pinned to commit SHAs with the version in a comment, and all run on Node 24.
`gradle/actions/setup-gradle` is deliberately held at v5: v6 bundles a proprietary caching component under separate terms
of use.

## SonarQube Cloud

The `sonar` block points analysis at project `larrydiamond_FixSilentBugsJava` in organization `larrydiamond-github`, using
the `SONAR_TOKEN` repository secret. Rule `java:S2699` ("tests should include assertions") is suppressed for `src/test/java`
only. Every test asserts through OpenRewrite's `RewriteTest.rewriteRun`, which Sonar doesn't recognise as an assertion.

Dependency lock files and Gradle verification metadata were tried and deliberately removed; SonarQube's findings about their
absence are accepted.

## Related pages

- [Quickstart](../quickstart.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
