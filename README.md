# FixSilentBugsJava

[![Maven Central Version](https://img.shields.io/maven-central/v/com.ldiamond/fixsilentbugsjava)](https://central.sonatype.com/artifact/com.ldiamond/fixsilentbugsjava)
[![GitHub Release](https://img.shields.io/github/v/release/larrydiamond/FixSilentBugsJava)](https://github.com/larrydiamond/FixSilentBugsJava/releases)
[![GitHub License](https://img.shields.io/github/license/larrydiamond/FixSilentBugsJava)](https://github.com/larrydiamond/FixSilentBugsJava/blob/main/LICENSE)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=bugs)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Code Smells](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=code_smells)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Technical Debt](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=sqale_index)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=vulnerabilities)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=sqale_rating)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=larrydiamond_FixSilentBugsJava&metric=coverage)](https://sonarcloud.io/summary/new_code?id=larrydiamond_FixSilentBugsJava)

[OpenRewrite](https://docs.openrewrite.org) recipes that automatically fix the silent bugs reported by
[ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests).

A silent bug compiles, runs and passes code review, but quietly does the wrong thing: a test that JUnit never runs, a
`@Transactional` that never opens a transaction, an `Optional` that is secretly null. ArchitectureUnitTests finds them;
these recipes fix them.

## Recipes

Run everything with `com.ldiamond.fixsilentbugs.FixSilentBugs`, or pick a group or a single recipe.

| Recipe | Fixes rule | What it does |
|---|---|---|
| **`FixSilentJUnit5Bugs`** (group) | | |
| `JUnit5TestsCantBeStatic` | `JUNIT5_TESTS_CANT_BE_STATIC` | Removes `static` from `@Test`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate` and `@ParameterizedTest` methods |
| `JUnit5TestsCantBePrivate` | `JUNIT5_TESTS_CANT_BE_PRIVATE` | Makes those test methods package-private |
| **`FixSilentSpringProxyBugs`** (group) | | |
| `AsyncMethodsMustBePublic` | `METHODS_WITH_THE_ASYNC_ANNOTATION_MUST_BE_PUBLIC` | Makes `@Async` methods `public` |
| `SpringProxiedMethodsMustNotBePrivateFinalOrStatic` | `SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC` | Makes private proxied methods `public` and removes `final`. Static methods are marked for review, because removing `static` would break every caller |
| `SpringProxiedMethodsShouldNotBeCalledInsideSameClass` | `SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS` | Routes `this.save()` and `save()` calls through a lazily injected reference to the bean's own proxy |
| `OptionalMethodsShouldNotReturnNull` | `OPTIONAL_NOT_NULLABLE`, `OPTIONAL_NOT_NULLABLE_JAVAX`, `OPTIONAL_NOT_NULLABLE_JSPECIFY`, `OPTIONAL_NOT_NULLABLE_SPRING` | Replaces `return null` with `return Optional.empty()` in methods returning `Optional`, and removes the `@Nullable` (jakarta, javax, JSpecify or Spring) |

All recipe names are in the `com.ldiamond.fixsilentbugs` package. Each recipe has a before-and-after example below.

## Examples

### `JUnit5TestsCantBeStatic`

Before:

```java
class OrderTest {
    @Test
    static void placesOrder() {   // JUnit never runs this test
        ...
    }
}
```

After:

```java
class OrderTest {
    @Test
    void placesOrder() {
        ...
    }
}
```

### `JUnit5TestsCantBePrivate`

Before:

```java
class OrderTest {
    @Test
    private void placesOrder() {   // JUnit never runs this test
        ...
    }
}
```

After:

```java
class OrderTest {
    @Test
    void placesOrder() {
        ...
    }
}
```

### `AsyncMethodsMustBePublic`

Before:

```java
@Service
public class Mailer {
    @Async
    void send(Email email) { ... }   // runs synchronously on the caller's thread
}
```

After:

```java
@Service
public class Mailer {
    @Async
    public void send(Email email) { ... }
}
```

### `SpringProxiedMethodsMustNotBePrivateFinalOrStatic`

Before:

```java
@Service
public class OrderService {
    @Transactional
    private void place(Order order) { ... }   // no transaction

    @Cacheable("prices")
    public final Price price(String sku) { ... }   // never cached, and injected fields are null

    @Transactional
    public static void archive() { ... }   // no transaction
}
```

After:

```java
@Service
public class OrderService {
    @Transactional
    public void place(Order order) { ... }

    @Cacheable("prices")
    public Price price(String sku) { ... }

    /*~~(Spring proxies cannot intercept static methods, so this annotation is ignored. Make the method an instance method by hand, then update its callers.)~~>*/@Transactional
    public static void archive() { ... }
}
```

The recipe only marks the static method, because making it an instance method would break every caller. The marker
shows in the dry-run report. If you apply the recipes instead, the comment may be written into the file, so delete it
once you have fixed the method.

### `SpringProxiedMethodsShouldNotBeCalledInsideSameClass`

Before:

```java
@Service
public class OrderService {
    public void placeAll(List<Order> orders) {
        orders.forEach(order -> place(order));   // bypasses the proxy: no transaction
    }

    @Transactional
    public void place(Order order) { ... }
}
```

After:

```java
@Service
public class OrderService {
    private OrderService self;

    @Autowired
    void setSelf(@Lazy OrderService self) {
        this.self = self;
    }

    public void placeAll(List<Order> orders) {
        orders.forEach(order -> self.place(order));
    }

    @Transactional
    public void place(Order order) { ... }
}
```

- It uses setter injection, not field injection, so the fix does not trip ArchitectureUnitTests' `ARCHUNIT_NO_CLASSES_SHOULD_USE_FIELD_INJECTION`.
  `@Lazy` avoids a circular-reference failure at startup, including on Spring Boot 2.6+, where circular references are banned by default.
- If the class already has an `@Autowired`, `@Inject` or `@Resource` field of its own type, the recipe reuses it.
- It leaves calls in constructors, static methods, initializers, anonymous classes and `@PostConstruct`/`@PreDestroy` methods alone,
  because the self reference cannot be used safely there.
- It only fixes classes annotated with a Spring stereotype (`@Component`, `@Service`, `@Repository`, `@Controller`,
  `@RestController`, `@Configuration`, or an annotation meta-annotated with one). In any other class, such as a bean
  declared through a `@Bean` method, it only marks the call, because a reference that is never injected would be null.
- Injecting the class's own type needs class-based (CGLIB) proxies, which Spring Boot uses by default. If you set
  `spring.aop.proxy-target-class=false` and the bean implements an interface, change the reference to the interface type.

### `OptionalMethodsShouldNotReturnNull`

Before:

```java
public class OrderRepository {
    @Nullable
    public Optional<Order> find(String id) {
        if (id.isEmpty()) {
            return null;   // callers expect an Optional and throw NullPointerException
        }
        return Optional.ofNullable(orders.get(id));
    }
}
```

After:

```java
public class OrderRepository {
    public Optional<Order> find(String id) {
        if (id.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(orders.get(id));
    }
}
```

The same fix applies whichever `@Nullable` the method uses: `jakarta.annotation`, `javax.annotation`,
`org.jspecify.annotations` (including `public @Nullable Optional<Order>`) or `org.springframework.lang`. A `return null`
inside a lambda or an anonymous class in the method is left alone, since it belongs to that lambda or class.

## Usage

The library is not published yet. Install it into your local Maven repository first:

```
./gradlew publishToMavenLocal
```

### Gradle

```kotlin
plugins {
    id("org.openrewrite.rewrite") version "latest.release"
}

repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    rewrite("com.ldiamond:fixsilentbugsjava:0.1.0-SNAPSHOT")
}

rewrite {
    activeRecipe("com.ldiamond.fixsilentbugs.FixSilentBugs")
}
```

Then run `./gradlew rewriteDryRun` to preview the changes, or `./gradlew rewriteRun` to apply them.

### Maven

```
mvn -U org.openrewrite.maven:rewrite-maven-plugin:run \
  -Drewrite.recipeArtifactCoordinates=com.ldiamond:fixsilentbugsjava:0.1.0-SNAPSHOT \
  -Drewrite.activeRecipes=com.ldiamond.fixsilentbugs.FixSilentBugs
```

Use `dryRun` instead of `run` to preview.

## Rules that are not fixed automatically

The other ArchitectureUnitTests rules are design and style decisions, not silent bugs, and most have no single correct
mechanical fix: layering between controllers, services and repositories; JPA entities returned from REST endpoints;
naming rules; Vector, Hashtable and similar legacy collections; Guava caching and EventBus; Apache Commons tuples; and the
ArchUnit library rules. `IS_METHODS_RETURN_PRIMITIVE_BOOLEAN` is also left alone, because changing `Boolean` to
`boolean` turns a null return into a `NullPointerException` at the unboxing.

## Building

Requires Java 17 or newer. Gradle downloads a JDK 17 toolchain if none is installed.

```
./gradlew build
```
