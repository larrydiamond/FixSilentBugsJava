# Files

- [JUnit 5 recipes](junit5-recipes.md) - JUnit5TestsCantBeStatic and JUnit5TestsCantBePrivate, which make JUnit Jupiter test methods that are silently skipped because they are static or private into methods JUnit runs.
- [Optional null recipe](optional-null-recipe.md) - OptionalMethodsShouldNotReturnNull, which replaces return null with Optional.empty() in methods returning java.util.Optional and removes the jakarta, javax, JSpecify or Spring @Nullable that advertised it.
- [Spring proxy visibility recipes](spring-proxy-visibility-recipes.md) - AsyncMethodsMustBePublic and SpringProxiedMethodsMustNotBePrivateFinalOrStatic, which make methods with proxy-applied Spring annotations overridable so the annotations take effect, and mark static ones for manual review.
- [Spring self-invocation recipe](spring-self-invocation-recipe.md) - SpringProxiedMethodsShouldNotBeCalledInsideSameClass, which finds calls that bypass a Spring bean's proxy and routes them through a lazily injected self reference, or marks them when the class is not recognisably a bean.
