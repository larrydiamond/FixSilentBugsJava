# FixSilentBugsJava

**Fix code don't spew warnings**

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
[ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests) and by
[SonarQube's Java rules](https://rules.sonarsource.com/java/), and a set of code cleanup rules, where OpenRewrite does not
already have a recipe.

A silent bug compiles, runs and passes code review, but quietly does the wrong thing: a test that JUnit never runs, a
`@Transactional` that never opens a transaction, an `Optional` that is secretly null, a `compareTo` result checked for exactly `-1`.
ArchitectureUnitTests and SonarQube find them; these recipes fix them.

## Usage

The library is published to Maven Central as `com.ldiamond:fixsilentbugsjava`.

### Gradle

```kotlin
plugins {
    id("org.openrewrite.rewrite") version "latest.release"
}

repositories {
    mavenCentral()
}

dependencies {
    rewrite("com.ldiamond:fixsilentbugsjava:5.0.0")
}

rewrite {
    activeRecipe("com.ldiamond.fixsilentbugs.FixSilentBugs")
}
```

Then run `./gradlew rewriteDryRun` to preview the changes, or `./gradlew rewriteRun` to apply them.

### Maven

```
mvn -U org.openrewrite.maven:rewrite-maven-plugin:run \
  -Drewrite.recipeArtifactCoordinates=com.ldiamond:fixsilentbugsjava:5.0.0 \
  -Drewrite.activeRecipes=com.ldiamond.fixsilentbugs.FixSilentBugs
```

Use `dryRun` instead of `run` to preview.

To try changes that are not released yet, run `./gradlew publishToMavenLocal` in this repository and add `mavenLocal()` to
your build's repositories.

## Recipes

Run everything with `com.ldiamond.fixsilentbugs.FixSilentBugs`, or pick a group or a single recipe.

| Recipe | What it does | Fixes rule |
|---|---|---|
| **`FixSilentJUnit5Bugs`** (group) | | |
| `JUnit5TestsCantBeStatic` | Removes `static` from `@Test`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate` and `@ParameterizedTest` methods | `JUNIT5_TESTS_CANT_BE_STATIC` |
| `JUnit5TestsCantBePrivate` | Makes those test methods package-private | `JUNIT5_TESTS_CANT_BE_PRIVATE` |
| `TestMethodsShouldNotHaveCompetingAnnotations` | Removes `@Test` from methods that also have `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory` or `@TestTemplate` | Sonar `S5967` |
| **`FixSilentSpringProxyBugs`** (group) | | |
| `AsyncMethodsMustBePublic` | Makes `@Async` methods `public` | `METHODS_WITH_THE_ASYNC_ANNOTATION_MUST_BE_PUBLIC` |
| `SpringProxiedMethodsMustNotBePrivateFinalOrStatic` | Makes private proxied methods `public` and removes `final`. Static methods are marked for review, because removing `static` would break every caller | `SPRING_PROXIED_METHODS_MUST_NOT_BE_PRIVATE_FINAL_OR_STATIC` |
| `SpringProxiedMethodsShouldNotBeCalledInsideSameClass` | Routes `this.save()` and `save()` calls through a lazily injected reference to the bean's own proxy | `SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS` |
| `RequestMappingMethodsMustNotBePrivate` | Makes private `@RequestMapping`, `@GetMapping` and other mapping methods `public` | Sonar `S3751` |
| `ConfigurationClassesMustNotBeFinal` | Removes `final` from `@Configuration` and `@SpringBootApplication` classes, unless `proxyBeanMethods = false` | Sonar `S9021` |
| `JpaEntitiesMustNotBeFinal` | Removes `final` from `@Entity` classes and their non-private instance methods | Sonar `S8947` |
| `TransactionalMethodsShouldRollBackForCheckedExceptions` | Adds `rollbackFor = Exception.class` to `@Transactional` on methods, or classes, that declare checked exceptions | Sonar `S8989` |
| `OptionalMethodsShouldNotReturnNull` | Replaces `return null` with `return Optional.empty()` in methods returning `Optional`, and removes the `@Nullable` (jakarta, javax, JSpecify or Spring) | `OPTIONAL_NOT_NULLABLE`, `OPTIONAL_NOT_NULLABLE_JAVAX`, `OPTIONAL_NOT_NULLABLE_JSPECIFY`, `OPTIONAL_NOT_NULLABLE_SPRING` |
| **`FixSilentConcurrencyBugs`** (group) | | |
| `DoubleCheckedLockingFieldsMustBeVolatile` | Makes a field lazily initialized with double-checked locking `volatile` | Double-checked locking without `volatile` lets another thread see a half-built object |
| `StaticFormatsAndCalendarsMustBeThreadLocal` | Wraps private static `SimpleDateFormat`, other `java.text.Format` and `Calendar` fields in a `ThreadLocal` | A static `SimpleDateFormat` or `Calendar` shared between threads returns wrong dates and numbers |
| `VolatileCompoundOperationsShouldUseAtomics` | Turns a private `volatile int` or `long` updated with `++`, `--`, `+=` or `-=` into an `AtomicInteger` or `AtomicLong` | Sonar `S3078` |
| `DoubleCheckedLockingShouldAssignLast` | Builds the object in a local variable and assigns the double-checked field last | Sonar `S3064` |
| `OverridesOfSynchronizedMethodsShouldBeSynchronized` | Makes overrides of `synchronized` methods `synchronized` | Sonar `S3551` |
| `GettersAndSettersShouldBeSynchronizedInPairs` | Makes a getter `synchronized` when its setter is, and the other way round | Sonar `S2886` |
| `ReadObjectShouldNotBeSynchronized` | Removes `synchronized` from `readObject`, where it has no effect | Sonar `S2675` |
| `ScheduledThreadPoolMaximumSizeShouldNotBeSet` | Removes `setMaximumPoolSize(..)` calls on a `ScheduledThreadPoolExecutor`, which ignores them | Sonar `S9132` |
| `WaitShouldBeCalledInALoop` | Turns an `if` around `wait()` or `await()` into a `while`, so a spurious wakeup checks the condition again | Sonar `S2274` |
| `ScheduledThreadPoolsShouldHaveCoreThreads` | Replaces a core pool size of `0` with `1` for a `ScheduledThreadPoolExecutor`, which may otherwise never run its tasks | Sonar `S2122` |
| `CatchBlockErrorLogsMustIncludeException` | Appends the caught exception to SLF4J and Log4j 2 `error(..)` calls in a catch block that leave it out | An error log in a catch block that leaves out the exception loses its stack trace and cause |
| **`FixSilentComparisonAndValueBugs`** (group) | | |
| `CompareToResultsShouldNotBeCheckedForSpecificValues` | Replaces `compareTo(..) == 1` and `== -1` (and `!=`) with a check of the sign | Sonar `S2200` |
| `CompareToShouldNotReturnIntegerMinValue` | Replaces `return Integer.MIN_VALUE;` with `return -1;` in `compareTo` and `compare` | Sonar `S2167` |
| `BigDecimalEqualsShouldBeCompareTo` | Replaces `a.equals(b)` with `a.compareTo(b) == 0` for two `BigDecimal`s, so 2.0 equals 2.00 | Sonar `S9351` |
| `ImmutableCollectionFactoriesShouldNotHaveDuplicates` | Removes repeated elements from `Set.of` and repeated key-value pairs from `Map.of`, which throw at runtime | Sonar `S9361` |
| `BareDotShouldNotBeUsedAsRegex` | Replaces the regex `"."` with `"\\."` in `split`, `replaceAll` and `replaceFirst` | Sonar `S9353` |
| `PipeAndFileSeparatorShouldBeQuotedInRegex` | Replaces the regex `"\|"` with `"\\\|"` and `File.separator` with `Pattern.quote(File.separator)` in the same methods | Sonar `S2639` |
| `ToStringShouldNotReturnNull` | Replaces `return null;` with `return "";` in `toString()` | Sonar `S2225` |
| `CreatedExceptionsShouldBeThrown` | Adds the missing `throw` to a statement that only creates a `RuntimeException` or `Error` | Sonar `S3984` |
| `RandomIntegersShouldUseNextInt` | Replaces `(int) (random.nextDouble() * 6)` with `random.nextInt(6)` | Sonar `S2140` |
| `HardCodedMathConstantsShouldUseMathFields` | Replaces `3.14`, `3.14159`, `2.718` and other cut-short π and e with `Math.PI` and `Math.E` | Sonar `S9133` |
| `CaseInsensitiveRegexShouldUseUnicodeCase` | Adds `UNICODE_CASE` (or `u` to `(?i)`) when a case-insensitive regex contains non-ASCII letters | Sonar `S5866` |
| `RemaindersOfHashCodesAndRandomNumbersShouldUseFloorMod` | Replaces `Math.abs(key.hashCode()) % n`, which is negative for `Integer.MIN_VALUE`, with `Math.floorMod(key.hashCode(), n)` | Sonar `S2676` |
| `OddnessChecksShouldWorkForNegativeNumbers` | Replaces `x % 2 == 1`, which is false for negative odd numbers, with `x % 2 != 0` | Sonar `S2197` |
| `NaNShouldBeCheckedWithIsNaN` | Replaces `x == Double.NaN`, which is always false, with `Double.isNaN(x)` | Sonar `S9147` |
| `ArithmeticShouldBeWidenedBeforeItIsDone` | Widens the first operand of `int` arithmetic that is stored as a `long`, `float` or `double`, so it can't overflow or round first | Sonar `S2184` |
| `ComparisonsShouldNotSubtract` | Replaces `return a - b;` in `compareTo`, `compare` and comparator lambdas with `Integer.compare(a, b)`, which can't overflow | Sonar `S9354` |
| `StringsShouldBeComparedWithCharSequencesUsingContentEquals` | Replaces `string.equals(builder)`, which is always false, with `string.contentEquals(builder)` | Sonar `S9394` |
| `InputStreamReadShouldReturnUnsignedBytes` | Adds `& 0xFF` to a `byte` returned from `InputStream.read()`, so the byte 255 isn't taken for the end of the stream | Sonar `S4517` |
| `IteratorNextShouldThrowNoSuchElementException` | Makes `Iterator.next()` throw `NoSuchElementException` when there is no next element | Sonar `S2272` |

`CodeCleanups` is a separate group of cleanups rather than bug fixes, so `FixSilentBugs` does not run it:

| Recipe | What it does | Fixes rule |
|---|---|---|
| `RemovePrintStackTraceOfLoggedException` | Removes `e.printStackTrace()` when the same block already passes `e` to a logger | `printStackTrace()` after logging the exception writes the stack trace twice, outside the logging configuration |
| `FinalFieldsWithConstantValuesShouldBeStatic` | Makes `final` instance fields holding a constant `static` | A `final` instance field holding a constant gives every object its own copy of the same value |
| `PublicStaticFieldsShouldBeFinal` | Makes `public static` fields `final` when nothing in the repository reassigns them | A `public static` field that isn't `final` is a global variable any code can overwrite |
| `RemoveResponseBodyInRestController` | Removes `@ResponseBody` from `@RestController` classes and their methods | Sonar `S6837` |
| `BeanValidationConstraintsShouldNotBeOnStaticFields` | Removes `@NotNull`, `@Valid` and other Bean Validation constraints from static fields, which are never validated | Sonar `S8954` |
| `ControllersWithResponseBodyShouldBeRestControllers` | Replaces `@Controller` with `@RestController` when the class, or every handler method, has `@ResponseBody` | Sonar `S6833` |
| `EqualsParametersShouldNotBeNonnull` | Removes `@Nonnull`, `@NonNull` and `@NotNull` nullness annotations from the parameter of `equals(Object)`, which must accept null | Sonar `S4454` |
| `ControlCharactersInLiteralsShouldBeEscaped` | Writes tabs, zero-width spaces and other invisible characters in string and character literals as `\t` or `\u200B` | Sonar `S2479` |
| **`SimplifyRegularExpressions`** (group) | | |
| `RedundantRegexQuantifiersShouldBeRemoved` | Removes `{1}` and `{1,1}` | Sonar `S6396` |
| `RegexQuantifiersAndClassesShouldBeConcise` | Uses `*`, `+`, `?`, `{n}`, `\d`, `\D`, `\w` and `\W` for their long forms | Sonar `S6353` |
| `SingleCharacterClassesShouldBeReplaced` | Replaces `[a]` with `a` and `[.]` with `\.` | Sonar `S6397` |
| `SuperfluousNonCapturingGroupsShouldBeRemoved` | Removes `(?:...)` groups that group nothing | Sonar `S6395` |
| `EmptyRegexGroupsShouldBeRemoved` | Removes empty `(?:)` groups | Sonar `S6331` |
| `DuplicateCharactersInRegexClassesShouldBeRemoved` | Removes characters a class already holds, as in `[aab]` or `[0-95]` | Sonar `S5869` |
| `SingleCharacterAlternationsShouldBeClasses` | Replaces `a\|b\|c` with `[abc]` | Sonar `S6035` |
| `RepeatedRegexSpacesShouldUseQuantifier` | Replaces several spaces in a row with ` {n}` | Sonar `S6326` |
| `RedundantRegexAlternativesShouldBeRemoved` | Removes an alternative that repeats an earlier one, as in `cat\|dog\|cat` | Sonar `S5855` |
| **`RemoveRedundantJavaCode`** (group) | | |
| `RedundantRecordMembersShouldBeRemoved` | Removes record constructors and accessors that only repeat the generated ones | Sonar `S6207` |
| `PermitsShouldBeOmittedForSubclassesInTheSameFile` | Removes a `permits` clause listing only subclasses in the same file | Sonar `S6217` |
| `RecordsShouldNotSetSerialVersionUidToZero` | Removes `serialVersionUID = 0L` from records | Sonar `S6219` |
| `ArrowCasesShouldNotEndWithBreak` | Removes the `break;` that ends an arrow-style `case` block | Sonar `S6205` |
| `FloatLiteralsShouldNotBeCastFromDouble` | Replaces `(float) 1.5` with `1.5f` | Sonar `S9386` |
| `ArrayInitializersShouldUseShorthand` | Replaces `int[] a = new int[]{1, 2}` with `int[] a = {1, 2}` | Sonar `S9439` |
| `QualifiedThisShouldNotBeUsedUnnecessarily` | Replaces `Outer.this` with `this` inside `Outer` itself | Sonar `S9434` |
| `RedundantAbstractMethodsShouldBeRemoved` | Removes abstract methods that repeat an interface method unchanged | Sonar `S3038` |
| `RedundantSupertypesShouldBeRemoved` | Removes `extends Object` and interfaces already inherited | Sonar `S1939` |
| `RedundantRangeChecksShouldBeRemoved` | Removes `x >= 0` from `x >= 0 && x >= 5`, where the other check already implies it | Sonar `S9392` |
| **`SimplifyJavaCode`** (group) | | |
| `StringsShouldBeParsedIntoPrimitives` | Replaces `Integer.valueOf(s).intValue()` and `new Integer(s)` stored as an `int` with `Integer.parseInt(s)` | Sonar `S2130` |
| `ValuesShouldNotBeBoxedOnlyToBeUnboxed` | Replaces `Integer.valueOf(i).longValue()` with `(long) i` | Sonar `S2153` |
| `ObjectsShouldNotBeCreatedOnlyToGetTheirClass` | Replaces `new Foo().getClass()` with `Foo.class` | Sonar `S2133` |
| `ThreadLocalsShouldUseWithInitial` | Replaces an anonymous `ThreadLocal` that only overrides `initialValue()` with `ThreadLocal.withInitial(..)` | Sonar `S4065` |
| `NullSafeEqualityShouldUseObjectsEquals` | Replaces `a != null ? a.equals(b) : b == null` with `Objects.equals(a, b)` | Sonar `S9390` |
| `SimpleStringFormatsShouldBeConcatenations` | Replaces `String.format("%s/%s", dir, name)` with `dir + "/" + name` when the format only has `%s` placeholders | Sonar `S9397` |
| `StringBuilderEmptinessShouldUseIsEmpty` | Replaces `sb.toString().isEmpty()` and `sb.length() == 0` with `sb.isEmpty()` (Java 15 and later) | Sonar `S3033` |
| `CollectionsShouldNotBeStreamedOnlyForForEach` | Replaces `list.stream().forEach(f)` with `list.forEach(f)` | Sonar `S3706` |
| `HashCollectionsShouldBeSizedWithFactoryMethods` | Replaces `new HashMap<>(n)` with `HashMap.newHashMap(n)`, which sizes the map for `n` entries (Java 19 and later) | Sonar `S6485` |
| `MonthsAndDaysOfWeekShouldUseEnums` | Replaces month and day numbers such as `LocalDate.of(2024, 1, 15)` with `Month` and `DayOfWeek` constants | Sonar `S8694` |
| `CurrentTimesShouldBeCreatedDirectly` | Replaces `LocalDate.from(ZonedDateTime.now(zone))` with `LocalDate.now(zone)` | Sonar `S8695` |
| `SwitchCasesShouldUseCommaSeparatedLabels` | Merges `case "a": case "b":` into `case "a", "b":` (Java 14 and later) | Sonar `S6208` |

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

### `TestMethodsShouldNotHaveCompetingAnnotations`

Before:

```java
@Test
@ParameterizedTest
@ValueSource(ints = {1, 2})
void positive(int price) {   // the @Test run fails: no argument for price
}
```

After:

```java
@ParameterizedTest
@ValueSource(ints = {1, 2})
void positive(int price) {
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

### `RequestMappingMethodsMustNotBePrivate`

Before:

```java
@GetMapping("/orders")
@PreAuthorize("hasRole('ADMIN')")
private List<Order> list() {   // the security proxy can't override it, so anyone can call it
    return orders.findAll();   // and orders is null on the proxy
}
```

After:

```java
@GetMapping("/orders")
@PreAuthorize("hasRole('ADMIN')")
public List<Order> list() {
    return orders.findAll();
}
```

### `ConfigurationClassesMustNotBeFinal`

Before:

```java
@Configuration
public final class AppConfig {   // Spring can't subclass it to proxy the @Bean methods
}
```

After:

```java
@Configuration
public class AppConfig {
}
```

Classes with `@Configuration(proxyBeanMethods = false)` are left alone, since Spring does not subclass them.

### `JpaEntitiesMustNotBeFinal`

Before:

```java
@Entity
public final class Customer {
    public final String getName() {   // on a lazy proxy this reads the proxy's empty field
        return name;
    }
}
```

After:

```java
@Entity
public class Customer {
    public String getName() {
        return name;
    }
}
```

Private and static methods are left alone, since proxies don't override them.

### `TransactionalMethodsShouldRollBackForCheckedExceptions`

Before:

```java
@Transactional
public void importFile(Path file) throws IOException {   // an IOException commits what was saved so far
    ...
}
```

After:

```java
@Transactional(rollbackFor = Exception.class)
public void importFile(Path file) throws IOException {
    ...
}
```

A class-level `@Transactional` is changed when one of the class's non-private methods declares a checked exception and
has no `@Transactional` of its own. Annotations that already set `rollbackFor`, `noRollbackFor` or their `ClassName`
forms are left alone. This changes behaviour: if a checked exception was meant to commit the transaction, use
`noRollbackFor` for it instead.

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

### `DoubleCheckedLockingFieldsMustBeVolatile`

Before:

```java
public class Registry {
    private static Registry instance;   // another thread can see this set before the Registry is constructed

    public static Registry getInstance() {
        if (instance == null) {
            synchronized (Registry.class) {
                if (instance == null) {
                    instance = new Registry();
                }
            }
        }
        return instance;
    }
}
```

After:

```java
public class Registry {
    private static volatile Registry instance;
    // getInstance() is unchanged
}
```

Making the whole method `synchronized` also works, but takes the lock on every call. `volatile` is the standard fix: it
is correct, keeps the lock-free read once the field is set, and leaves the locking as written.

### `StaticFormatsAndCalendarsMustBeThreadLocal`

Before:

```java
public class Report {
    private static final SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");   // shared by every thread

    String day(Date date) {
        return format.format(date);
    }
}
```

After:

```java
public class Report {
    private static final ThreadLocal<SimpleDateFormat> format = ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd"));

    String day(Date date) {
        return format.get().format(date);
    }
}
```

Removing `static` is not enough: the object is still shared between threads when there is one instance of the class,
such as a Spring bean. Fields that are reassigned, annotated, not private, or already guarded with
`synchronized (format)` are left alone. For new code, `java.time.format.DateTimeFormatter` is immutable and thread-safe.

### `VolatileCompoundOperationsShouldUseAtomics`

Before:

```java
private volatile int hits;

void hit() {
    hits++;   // read, then write: two threads can both add one and lose an update
}

int hits() {
    return hits;
}
```

After:

```java
private final AtomicInteger hits = new AtomicInteger();

void hit() {
    hits.getAndIncrement();
}

int hits() {
    return hits.get();
}
```

Only private fields are changed, so every use is in the class. A field used with `*=` or another operator that has no
atomic equivalent, or assigned inside a larger expression, is left alone.

### `DoubleCheckedLockingShouldAssignLast`

Before:

```java
if (config == null) {
    synchronized (this) {
        if (config == null) {
            config = new Config();
            config.load();   // other threads can already see config, not yet loaded
        }
    }
}
```

After:

```java
if (config == null) {
    synchronized (this) {
        if (config == null) {
            Config configLocal = new Config();
            configLocal.load();
            config = configLocal;
        }
    }
}
```

Blocks that return, throw, break or continue after the assignment, or assign the field again, are left alone. The
field still needs to be `volatile`, which `DoubleCheckedLockingFieldsMustBeVolatile` adds.

### `OverridesOfSynchronizedMethodsShouldBeSynchronized`

Before:

```java
class SavingsAccount extends Account {
    @Override
    public void deposit(int amount) {   // Account.deposit is synchronized; this one isn't
        balance += amount;
    }
}
```

After:

```java
class SavingsAccount extends Account {
    @Override
    public synchronized void deposit(int amount) {
        balance += amount;
    }
}
```

### `GettersAndSettersShouldBeSynchronizedInPairs`

Before:

```java
public synchronized void setName(String name) {
    this.name = name;
}

public String getName() {   // can go on returning the old name after another thread set a new one
    return name;
}
```

After:

```java
public synchronized void setName(String name) {
    this.name = name;
}

public synchronized String getName() {
    return name;
}
```

Only simple accessors count: a getter whose only statement is `return field;` and a setter whose only statement assigns
its parameter to the field.

### `ReadObjectShouldNotBeSynchronized`

Before:

```java
private synchronized void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
    in.defaultReadObject();
}
```

After:

```java
private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
    in.defaultReadObject();
}
```

### `ScheduledThreadPoolMaximumSizeShouldNotBeSet`

Before:

```java
ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(2);
scheduler.setMaximumPoolSize(10);   // the pool never grows past 2
```

After:

```java
ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(2);
```

If the pool needs more threads, raise its core pool size instead.

### `WaitShouldBeCalledInALoop`

Before:

```java
synchronized (lock) {
    if (message == null) {
        lock.wait();   // a spurious wakeup returns with message still null
    }
}
```

After:

```java
synchronized (lock) {
    while (message == null) {
        lock.wait();
    }
}
```

Only an `if` without an `else` whose body is just the `wait(..)` or `Condition.await*(..)` call is changed, and only when no
loop already surrounds it.

### `ScheduledThreadPoolsShouldHaveCoreThreads`

Before:

```java
ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(0);   // may never run a task
ScheduledExecutorService timer = Executors.newScheduledThreadPool(0);
```

After:

```java
ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1);
ScheduledExecutorService timer = Executors.newScheduledThreadPool(1);
```

`setCorePoolSize(0)` on a `ScheduledThreadPoolExecutor` becomes `setCorePoolSize(1)` too. See JDK-8129861.

### `CatchBlockErrorLogsMustIncludeException`

Before:

```java
try {
    charge(order);
} catch (PaymentException e) {
    logger.error("Payment failed for " + order.getId() + ": " + e.getMessage());   // no stack trace, no cause
}
```

After:

```java
try {
    charge(order);
} catch (PaymentException e) {
    logger.error("Payment failed for " + order.getId() + ": " + e.getMessage(), e);
}
```

SLF4J and Log4j 2 log a `Throwable` passed as the last argument as the exception, after filling any `{}` placeholders.
Calls that already pass a `Throwable`, and calls inside a lambda or class within the catch block, are left alone.

### `CompareToResultsShouldNotBeCheckedForSpecificValues`

Before:

```java
if (version.compareTo(minimum) == -1) {   // String.compareTo returns -2 for "1.2" vs "1.4"
    upgrade();
}
```

After:

```java
if (version.compareTo(minimum) < 0) {
    upgrade();
}
```

Covers `Comparable.compareTo` and `Comparator.compare`, with the 1 or -1 on either side of `==` or `!=`.

### `CompareToShouldNotReturnIntegerMinValue`

Before:

```java
public int compareTo(Task other) {
    if (other == null) {
        return Integer.MIN_VALUE;   // -compareTo(..) to reverse the order is still MIN_VALUE
    }
    return Integer.compare(priority, other.priority);
}
```

After:

```java
public int compareTo(Task other) {
    if (other == null) {
        return -1;
    }
    return Integer.compare(priority, other.priority);
}
```

Only `return` statements directly in an `int compareTo(T)` or `int compare(T, T)` method are changed.

### `BigDecimalEqualsShouldBeCompareTo`

Before:

```java
if (!total.equals(paid)) {   // false for 10.0 and 10.00
    sendReminder();
}
```

After:

```java
if (!(total.compareTo(paid) == 0)) {
    sendReminder();
}
```

Both sides must be `BigDecimal`. `compareTo` throws a `NullPointerException` for a null argument where `equals`
returns `false`, so check the argument can't be null. `Objects.equals(a, b)` is left alone.

### `ImmutableCollectionFactoriesShouldNotHaveDuplicates`

Before:

```java
static final Set<String> CODES = Set.of("EUR", "USD", "EUR");   // IllegalArgumentException when the class loads
```

After:

```java
static final Set<String> CODES = Set.of("EUR", "USD");
```

Only literals, variables and fields count as duplicates. A `Map.of` key repeated with a different value is left alone.

### `BareDotShouldNotBeUsedAsRegex`

Before:

```java
String[] parts = version.split(".");   // always an empty array
```

After:

```java
String[] parts = version.split("\\.");
```

### `PipeAndFileSeparatorShouldBeQuotedInRegex`

Before:

```java
String[] cells = row.split("|");                 // splits between every character
String[] dirs = path.split(File.separator);      // PatternSyntaxException on Windows
```

After:

```java
String[] cells = row.split("\\|");
String[] dirs = path.split(Pattern.quote(File.separator));
```

### `ToStringShouldNotReturnNull`

Before:

```java
public String toString() {
    if (name == null) {
        return null;   // "Hello " + user prints "Hello null"; user.toString().trim() throws
    }
    return name;
}
```

After:

```java
public String toString() {
    if (name == null) {
        return "";
    }
    return name;
}
```

Returns inside lambdas and anonymous classes in the method are left alone.

### `CreatedExceptionsShouldBeThrown`

Before:

```java
if (amount < 0) {
    new IllegalArgumentException("negative amount");   // created, never thrown
}
```

After:

```java
if (amount < 0) {
    throw new IllegalArgumentException("negative amount");
}
```

Only unchecked exceptions, and only when the statement is the last in its block or the body of an `if` or `else`, so
the change never needs a `throws` clause or makes code unreachable.

### `RandomIntegersShouldUseNextInt`

Before:

```java
int face = (int) (random.nextDouble() * 6);
```

After:

```java
int face = random.nextInt(6);
```

Covers `Random` and its subclasses, with `nextDouble()` or `nextFloat()`. Only positive integer literal bounds are
changed, because `nextInt` throws for a bound of zero or less.

### `HardCodedMathConstantsShouldUseMathFields`

Before:

```java
double area = 3.14159 * r * r;
```

After:

```java
double area = Math.PI * r * r;
```

A `double` literal counts when its digits are the start of π (at least `3.14`) or of e (at least `2.718`). Rounded
values such as `3.1416` and `float` literals are left alone.

### `CaseInsensitiveRegexShouldUseUnicodeCase`

Before:

```java
Pattern city = Pattern.compile("zürich", Pattern.CASE_INSENSITIVE);   // doesn't match "ZÜRICH"
```

After:

```java
Pattern city = Pattern.compile("zürich", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
```

Inline flags are fixed the same way: `(?i)` becomes `(?iu)`. ASCII-only regexes are left alone.

### `RemaindersOfHashCodesAndRandomNumbersShouldUseFloorMod`

Before:

```java
int bucket = Math.abs(key.hashCode()) % buckets;   // negative when hashCode() is Integer.MIN_VALUE
```

After:

```java
int bucket = Math.floorMod(key.hashCode(), buckets);
```

Applies to `hashCode()`, `Objects.hash`, `Objects.hashCode`, `Arrays.hashCode`, `System.identityHashCode` and
`Random.nextInt()` and `nextLong()`, and only when the divisor isn't negative.

### `OddnessChecksShouldWorkForNegativeNumbers`

Before:

```java
boolean odd = x % 2 == 1;    // -3 % 2 is -1, so false for negative odd numbers
boolean even = x % 2 != 1;   // true for negative odd numbers
```

After:

```java
boolean odd = x % 2 != 0;
boolean even = x % 2 == 0;
```

### `NaNShouldBeCheckedWithIsNaN`

Before:

```java
if (result == Double.NaN) { ... }   // never true: NaN isn't equal to anything
```

After:

```java
if (Double.isNaN(result)) { ... }
```

`!=` becomes `!Double.isNaN(..)`, and `Float.NaN` comparisons use `Float.isNaN`.

### `ArithmeticShouldBeWidenedBeforeItIsDone`

Before:

```java
long millisInYear = 1_000 * 3_600 * 24 * 365;   // overflows int
float twoThirds = 2 / 3;                          // 0
Date date = new Date(seconds * 1_000);
```

After:

```java
long millisInYear = 1_000L * 3_600 * 24 * 365;
float twoThirds = 2F / 3;
Date date = new Date((long) seconds * 1_000);
```

Covers variable initializers, assignments, `return` statements and method arguments. `+`, `-` and `*` chains are
widened for a `long`; `/` is widened too for a `float` or `double`. Literal arithmetic that fits in an `int` is left
alone.

### `ComparisonsShouldNotSubtract`

Before:

```java
public int compareTo(Task other) {
    return this.priority - other.priority;   // overflows for large differences
}
```

After:

```java
public int compareTo(Task other) {
    return Integer.compare(this.priority, other.priority);
}
```

`(int) (a - b)` of `long`, `float` or `double` values becomes `Long.compare`, `Float.compare` or `Double.compare`.

### `StringsShouldBeComparedWithCharSequencesUsingContentEquals`

Before:

```java
StringBuilder actual = render();
return expected.equals(actual);   // always false: a StringBuilder is never a String
```

After:

```java
StringBuilder actual = render();
return expected.contentEquals(actual);
```

### `InputStreamReadShouldReturnUnsignedBytes`

Before:

```java
@Override
public int read() {
    return buffer[position++];   // the byte 0xFF is returned as -1, the end of the stream
}
```

After:

```java
@Override
public int read() {
    return buffer[position++] & 0xFF;
}
```

### `IteratorNextShouldThrowNoSuchElementException`

Before:

```java
@Override
public String next() {
    return items[index++];   // throws ArrayIndexOutOfBoundsException at the end
}
```

After:

```java
@Override
public String next() {
    if (!hasNext()) {
        throw new NoSuchElementException();
    }
    return items[index++];
}
```

An `if (!hasNext())` guard that already comes first is changed to throw `NoSuchElementException`. Methods that only throw,
or that get their element from another iterator, queue or `Optional` that throws for them, are left alone.

### `RemovePrintStackTraceOfLoggedException`

Before:

```java
} catch (IOException e) {
    logger.error("Import failed", e);
    e.printStackTrace();   // the same stack trace again, on standard error
}
```

After:

```java
} catch (IOException e) {
    logger.error("Import failed", e);
}
```

### `FinalFieldsWithConstantValuesShouldBeStatic`

Before:

```java
public class RetryPolicy {
    private final int maxRetries = 3;
}
```

After:

```java
public class RetryPolicy {
    private static final int maxRetries = 3;
}
```

Only primitive and `String` fields whose initializer is built from literals qualify. Annotated fields, and fields of
`Serializable` classes, are left alone.

### `PublicStaticFieldsShouldBeFinal`

Before:

```java
public class Defaults {
    public static String REGION = "us-east-1";   // any code can overwrite it
}
```

After:

```java
public class Defaults {
    public static final String REGION = "us-east-1";
}
```

The recipe checks every source file in the repository first, and leaves alone any field that one of them assigns. Code
outside the repository, such as the users of a published library, can no longer assign the field.

### `RemoveResponseBodyInRestController`

Before:

```java
@RestController
class OrderController {
    @GetMapping("/orders")
    @ResponseBody
    public List<Order> list() { ... }
}
```

After:

```java
@RestController
class OrderController {
    @GetMapping("/orders")
    public List<Order> list() { ... }
}
```

### `BeanValidationConstraintsShouldNotBeOnStaticFields`

Before:

```java
@NotNull
private static String region;   // never validated
```

After:

```java
private static String region;
```

Covers the Jakarta and javax `constraints` packages, Hibernate Validator's constraints, and `@Valid`.

### `ControllersWithResponseBodyShouldBeRestControllers`

Before:

```java
@Controller
@ResponseBody
public class GreetingController {
    @GetMapping("/hello")
    public String hello() { ... }
}
```

After:

```java
@RestController
public class GreetingController {
    @GetMapping("/hello")
    public String hello() { ... }
}
```

A `@Controller` whose handler methods all have `@ResponseBody` is changed the same way. One handler without it, which
renders a view, keeps the class a `@Controller`.

### `EqualsParametersShouldNotBeNonnull`

Before:

```java
public boolean equals(@Nonnull Object obj) { ... }
```

After:

```java
public boolean equals(Object obj) { ... }
```

Lombok's `@NonNull` and Bean Validation's `@NotNull` are left alone, because they are checked at run time and removing
them would change what the method does.

### `ControlCharactersInLiteralsShouldBeEscaped`

Before:

```java
String columns = "name<TAB>size";        // a raw tab, which looks like spaces
String joined = "foo<U+200B>bar";        // a raw zero-width space, which looks like nothing
```

After:

```java
String columns = "name\tsize";
String joined = "foo\u200Bbar";
```

Text blocks are left alone, because their whitespace is part of their layout.

### `SimplifyRegularExpressions`

The nine regex cleanups each make one kind of change. Together:

| Before | After | Recipe |
|---|---|---|
| `"ab{1}c"` | `"abc"` | `RedundantRegexQuantifiersShouldBeRemoved` |
| `"[0-9]{1,}"` | `"\\d+"` | `RegexQuantifiersAndClassesShouldBeConcise` |
| `"[.]"` | `"\\."` | `SingleCharacterClassesShouldBeReplaced` |
| `"(?:abc)def"` | `"abcdef"` | `SuperfluousNonCapturingGroupsShouldBeRemoved` |
| `"a(?:)b"` | `"ab"` | `EmptyRegexGroupsShouldBeRemoved` |
| `"[0-95]"` | `"[0-9]"` | `DuplicateCharactersInRegexClassesShouldBeRemoved` |
| `"x(?:y\|z)+"` | `"x[yz]+"` | `SingleCharacterAlternationsShouldBeClasses` |
| `"a   b"` | `"a {3}b"` | `RepeatedRegexSpacesShouldUseQuantifier` |
| `"cat\|dog\|cat"` | `"cat\|dog"` | `RedundantRegexAlternativesShouldBeRemoved` |

Only string literals passed to `Pattern.compile`, `Pattern.matches`, `String.matches`, `split`, `replaceAll` and
`replaceFirst` are changed. The recipes leave a regex alone when it uses syntax they don't parse (such as `\Q...\E`,
hexadecimal or Unicode escapes, or nested and intersected classes), the `LITERAL` or `COMMENTS` flag, or flags that
aren't `Pattern` constants. They also leave alone any change that would renumber capturing groups or merge a back
reference with a following digit. Every rewritten regex is checked to compile, and every rewritten character class is
checked to match exactly the same characters as before.

### `RemoveRedundantJavaCode`

The ten recipes each remove one kind of repetition:

```java
// Before
record Point(int x, int y) {
    Point {
    }

    public int x() {
        return x;
    }
}

sealed interface Shape permits Circle, Square { }   // Circle and Square are in this file

class Names extends ArrayList<String> implements List<String> { }

float half = (float) 0.5;
int[] sizes = new int[]{1, 2, 3};
boolean valid = x >= 0 && x >= 5 && x <= 100;

// After
record Point(int x, int y) {
}

sealed interface Shape { }

class Names extends ArrayList<String> { }

float half = 0.5f;
int[] sizes = {1, 2, 3};
boolean valid = x >= 5 && x <= 100;
```

Each one is conservative:

- Record members and abstract methods with comments, or annotations other than `@Override`, are kept. A canonical
  constructor is removed only when every statement is `this.x = x;`.
- `(float) 0.1` becomes `0.1f` only when both give exactly the same `float`.
- Array shorthand is used only when the declared type equals the array type, never with `var`.
- `Outer.this` is kept inside anonymous classes, where `this` would mean the anonymous instance.
- Removing an inherited interface from `implements` changes what `Class.getInterfaces()` returns. That only matters to
  code that reflects on the interfaces a class declares directly.
- Range checks are only removed from `&&` chains comparing a primitive local variable, parameter or field of `this`
  with a number. A check that comes before the one that implies it is kept unless only such comparisons are between
  them, so removing it can't let other code run where it didn't before.

### `SimplifyJavaCode`

The twelve recipes each replace a longer way of getting a result with the JDK method that gives it directly:

| Before | After | Recipe |
|---|---|---|
| `Integer.valueOf(s).intValue()` | `Integer.parseInt(s)` | `StringsShouldBeParsedIntoPrimitives` |
| `Integer.valueOf(i).longValue()` | `(long) i` | `ValuesShouldNotBeBoxedOnlyToBeUnboxed` |
| `new Foo().getClass()` | `Foo.class` | `ObjectsShouldNotBeCreatedOnlyToGetTheirClass` |
| `new ThreadLocal<>() { protected T initialValue() { return x; } }` | `ThreadLocal.withInitial(() -> x)` | `ThreadLocalsShouldUseWithInitial` |
| `a != null ? a.equals(b) : b == null` | `Objects.equals(a, b)` | `NullSafeEqualityShouldUseObjectsEquals` |
| `String.format("%s/%s", dir, name)` | `dir + "/" + name` | `SimpleStringFormatsShouldBeConcatenations` |
| `sb.toString().isEmpty()` | `sb.isEmpty()` | `StringBuilderEmptinessShouldUseIsEmpty` |
| `names.stream().forEach(System.out::println)` | `names.forEach(System.out::println)` | `CollectionsShouldNotBeStreamedOnlyForForEach` |
| `new HashMap<>(1_000)` | `HashMap.newHashMap(1_000)` | `HashCollectionsShouldBeSizedWithFactoryMethods` |
| `LocalDate.of(2024, 1, 15)` | `LocalDate.of(2024, Month.JANUARY, 15)` | `MonthsAndDaysOfWeekShouldUseEnums` |
| `LocalDate.from(ZonedDateTime.now(zone))` | `LocalDate.now(zone)` | `CurrentTimesShouldBeCreatedDirectly` |
| `case "a": case "b": run();` | `case "a", "b": run();` | `SwitchCasesShouldUseCommaSeparatedLabels` |

Each one is conservative:

- `new HashMap<>(n)` sizes the table for `n` buckets, so it resizes before holding `n` entries; `newHashMap(n)` sizes it
  for `n` entries. That is a change in how much memory the map takes up front, not in what it holds.
- `String.format` is only replaced when every placeholder is `%s` (and `%%`), each `%s` is separated by literal text, and
  no argument is null, an array or `Formattable`.
- `getMonthValue() == 9` becomes `getMonth() == Month.SEPTEMBER`, and `getDayOfWeek().getValue() == 6` becomes
  `getDayOfWeek() == DayOfWeek.SATURDAY`. Numbers that aren't a month or a day of the week are left alone.
- `T.from(U.now(..))` is only replaced when `T.now(..)` takes the same argument and gives the same value. So
  `Instant.from(ZonedDateTime.now(zone))` is left alone, because `Instant.now` takes no zone, and so is
  `ZonedDateTime.from(OffsetDateTime.now())`, because its zone is a fixed offset rather than the system's region.
- `StringBuilder.isEmpty()` needs Java 15, `HashMap.newHashMap` Java 19 and several case labels Java 14; the recipes only
  run on code for those versions.

## Code cleanup rules that OpenRewrite already fixes

These code cleanup rules already have an OpenRewrite recipe, so this project does not repeat them:

| Code cleanup rule | OpenRewrite recipe | Module |
|---|---|---|
| `assertTrue(a.equals(b))` instead of `assertEquals(a, b)` | `org.openrewrite.java.testing.cleanup.AssertTrueEqualsToAssertEquals` | `rewrite-testing-frameworks` |
| `collection.size() == 0` instead of `collection.isEmpty()` | `org.openrewrite.staticanalysis.IsEmptyCallOnCollections` | `rewrite-static-analysis` |
| Strings compared with `==` | `org.openrewrite.staticanalysis.ReferentialEqualityToObjectEquals` | `rewrite-static-analysis` |
| `variable.equals("literal")`, which throws when the variable is null | `org.openrewrite.staticanalysis.EqualsAvoidsNull` | `rewrite-static-analysis` |
| Redundant `new String(s)` | `tech.picnic.errorprone.refasterrules.StringRulesRecipes$StringIdentityRecipe` | `rewrite-third-party` |
| `java.util.Random` used where `SecureRandom` is needed | `org.openrewrite.java.security.SecureRandom` | `rewrite-java-security` (Moderne Proprietary License) |
| `@Transactional` on a method that is not `public` | `SpringProxiedMethodsMustNotBePrivateFinalOrStatic`, in this project | |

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

The build runs the recipe tests, PIT mutation testing, and
[ArchitectureUnitTests](https://github.com/larrydiamond/ArchitectureUnitTests) against this project's own classes, so the
recipes' code follows the same rules the recipes enforce.

## Contributing

We welcome contributions from the community to enhance the functionality and usability of this library. If you have any suggestions, bug reports, or feature requests, please open an issue or submit a pull request on GitHub.

## License

This library is licensed under the Apache 2.0 License. See the [LICENSE](LICENSE) file for details.

We have done this intentionally to ease use of this project.

## Contact

For any inquiries or support, feel free to contact us at ldiamond AT ldiamond DOT com.   

This project is not owned by Moderne (the owner of OpenRewrite) nor do we own Moderne.   They don't yet know we exist.   No ownership relationship or management relationship exists.

## Copyright
Copyright 2026, 2027 Larry Diamond.   All rights reserved
