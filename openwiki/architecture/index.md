# Files

- [Architecture overview](overview.md) - How the FixSilentBugsJava recipe library is organized into imperative OpenRewrite recipes, declarative composite recipes and shared helpers, and how it relates to the ArchitectureUnitTests rules it fixes.
- [Shared helpers: modifiers and annotation lists](shared-helpers.md) - The package-private helpers every recipe builds on, MethodModifiers for formatting-preserving modifier edits, and JUnit5TestMethods and SpringProxiedAnnotations for the annotation lists that decide which methods a recipe touches.
