# Files

- [Architecture overview](overview.md) - How the FixSilentBugsJava recipe library is organized into imperative OpenRewrite recipes, declarative composite recipes and shared helpers, and how it relates to the ArchitectureUnitTests rules and code cleanup rules it implements.
- [Shared helpers: modifiers and annotation lists](shared-helpers.md) - The package-private helpers every recipe builds on, MethodModifiers and FieldModifiers for formatting-preserving modifier edits and field identity, and JUnit5TestMethods and SpringProxiedAnnotations for the annotation lists that decide which methods a recipe touches.
