# Files

- [Architecture overview](overview.md) - How the FixSilentBugsJava recipe library is organized into imperative OpenRewrite recipes, declarative composite recipes and shared helpers, and how it relates to the ArchitectureUnitTests rules, SonarQube Java rules and code cleanup rules it implements.
- [Shared helpers: modifiers and annotation lists](shared-helpers.md) - The package-private helpers every recipe builds on, MethodModifiers and FieldModifiers for formatting-preserving modifier edits and field identity, JUnit5TestMethods and SpringProxiedAnnotations for the annotation lists that decide which methods a recipe touches, and Enclosing and RegexArguments for the method a return belongs to and the String methods that take a regular expression.
