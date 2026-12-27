---
type: recipe-family
title: Concurrency recipes
description: The eight FixSilentConcurrencyBugs recipes, two code cleanup rules (volatile double-checked locking, ThreadLocal formatters) and six SonarQube rules (atomics for volatile counters, assign-last double-checked locking, synchronized overrides and accessor pairs, and removing synchronization that has no effect); how each detects its pattern, what it leaves alone, and why it chose its fix.
tags: [recipes, concurrency, code-cleanup, volatile, threadlocal, synchronized, atomics, sonarqube]
sources:
  - id: openwiki-source-ddd4dbc444bd33a086d71f3b
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/DoubleCheckedLockingFieldsMustBeVolatile.java
  - id: openwiki-source-053cc0d92ec8a4ca95fcde2e
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/DoubleCheckedLockingShouldAssignLast.java
  - id: openwiki-source-4cd09de778962c377fed90aa
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/GettersAndSettersShouldBeSynchronizedInPairs.java
  - id: openwiki-source-129162c195490ca50c12adb9
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/OverridesOfSynchronizedMethodsShouldBeSynchronized.java
  - id: openwiki-source-a57f5c93a8661f947ebd236c
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ReadObjectShouldNotBeSynchronized.java
  - id: openwiki-source-5099b0260f352698a77ea389
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ScheduledThreadPoolMaximumSizeShouldNotBeSet.java
  - id: openwiki-source-67e9440bd9fe578dee46222e
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/StaticFormatsAndCalendarsMustBeThreadLocal.java
  - id: openwiki-source-95ab958a084126ad2a3bd64e
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/VolatileCompoundOperationsShouldUseAtomics.java
  - id: openwiki-source-53773fd00fa7cea27a2b5e2e
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/ConcurrencyTest.java
  - id: openwiki-source-b41d2a917470c24920056eef
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SynchronizationTest.java
generated: { by: "claude-code", at: "2026-12-25T21:32:02.665Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-25T21:32:02.665Z
---

# Concurrency recipes

All eight recipes are in the `FixSilentConcurrencyBugs` composite, which `FixSilentBugs` runs. The first two implement
code cleanup rules; the other six implement SonarQube rules and return their `RSPEC-Snnnn` id as their only tag. Each
chooses the fix that is correct in the most situations, and leaves code alone when it cannot tell the change is safe.

| Recipe | Rule | Change |
|---|---|---|
| `DoubleCheckedLockingFieldsMustBeVolatile` | code cleanup | Adds `volatile` to a double-checked field |
| `StaticFormatsAndCalendarsMustBeThreadLocal` | code cleanup | Wraps a static `Format` or `Calendar` in a `ThreadLocal` |
| `VolatileCompoundOperationsShouldUseAtomics` | S3078 | Turns a `volatile int`/`long` counter into `AtomicInteger`/`AtomicLong` |
| `DoubleCheckedLockingShouldAssignLast` | S3064 | Builds the object in a local and assigns the field last |
| `OverridesOfSynchronizedMethodsShouldBeSynchronized` | S3551 | Adds `synchronized` to overrides of synchronized methods |
| `GettersAndSettersShouldBeSynchronizedInPairs` | S2886 | Makes a getter and setter both `synchronized` when one is |
| `ReadObjectShouldNotBeSynchronized` | S2675 | Removes `synchronized` from `readObject(ObjectInputStream)` |
| `ScheduledThreadPoolMaximumSizeShouldNotBeSet` | S9132 | Removes `setMaximumPoolSize` calls on a `ScheduledThreadPoolExecutor` |

## DoubleCheckedLockingFieldsMustBeVolatile

**Bug.** Double-checked locking reads the field once without the lock. Unless the field is `volatile`, the Java memory model
allows another thread to see the field assigned before the object it refers to is fully constructed.

**Fix.** Adds `volatile` to the field, through `FieldModifiers.add`, so it lands in conventional order (`private static
volatile`). Making the whole method `synchronized` would also be correct, but takes the lock on every call and
changes which monitor is held when the code locked on something other than the class. `volatile` keeps the lock-free fast
path and the original locking.

**Detection.** For each class, after visiting its nested classes, the recipe scans that class's own code (not nested classes,
which are handled on their own visit) for:

1. an `if` with no `else` whose condition is `field == null`, `null == field` or `this.field == null` (parentheses allowed);
2. whose then-part is, or is a block holding only, a `synchronized` statement;
3. whose body contains, as a top-level statement, an `if` that null-checks the same field.

Only fields owned by the class being visited count, identified through type attribution, so a local variable or a field of
another class with the same name never matches. Declarations already `volatile`, or `final`, are left alone. When one
declaration holds several variables, `volatile` applies to all of them, which is harmless.

**Not detected.** The local-variable form of the idiom (`Foo result = field; if (result == null) ...`). A field that is
used after the assignment inside the lock to finish initialising the object stays unsafe even with `volatile`;
`DoubleCheckedLockingShouldAssignLast` fixes that case.

## StaticFormatsAndCalendarsMustBeThreadLocal

**Bug.** `SimpleDateFormat`, `DecimalFormat`, `MessageFormat` and every other `java.text.Format`, and `Calendar`, keep
working state in instance fields. A static one is shared by every thread, and concurrent calls corrupt each other's results
without throwing.

**Fix.** The declaration becomes `ThreadLocal<Type> name = ThreadLocal.withInitial(() -> <original initializer>)`, keeping
its modifiers, and every read of the field (`name`, `this.name` or `Owner.name`) becomes `name.get()`. Removing
`static` instead is not enough: it still shares the object between threads whenever the class has a single instance, as a Spring bean
does. The declaration is rebuilt with a context-sensitive `JavaTemplate`; each read is wrapped with a template typed as
`ThreadLocal<Type>`.

**Eligibility.** The recipe works in two passes over the file. A field is converted only when it:

- is declared directly in a class body, `private` and `static`, so every reference is in this file;
- declares a type assignable to `java.text.Format` or `java.util.Calendar`;
- has exactly one variable, with an initializer, and no annotations.

The second pass removes any candidate that is assigned anywhere in the file, or used as the lock of a `synchronized`
statement: code that already locks on the formatter is thread-safe and is left as written.

**Behavior change.** Each thread's copy is created on that thread's first use. For `Calendar.getInstance()` the calendar's
initial time is therefore the time of first use, not of class loading; code that relied on that is rare and was racy anyway.

## VolatileCompoundOperationsShouldUseAtomics (S3078)

**Bug.** `volatile` makes each read and write visible, but `count++` is a read then a write. Two threads can read the same
value and both write it back plus one, so updates are lost under load without an error.

**Fix.** The field becomes `final AtomicInteger` or `final AtomicLong`, keeping its other modifiers and dropping
`volatile`; the initializer moves into the constructor call (`new AtomicInteger(5)`), or `new AtomicInteger()` when there
was none. Every use in the class is rewritten: `++x`/`x++`/`--x`/`x--` become `incrementAndGet`/`getAndIncrement`/
`decrementAndGet`/`getAndDecrement`, `x += n` becomes `x.addAndGet(n)`, `x -= n` becomes `x.addAndGet(-(n))`, a
statement `x = n` becomes `x.set(n)`, and any other read becomes `x.get()`. `this.x` is handled like `x`.

**Eligibility.** A field is converted only when it is declared alone, `private`, `volatile`, not `final`, unannotated and of
type `int` or `long`; is updated with `++`, `--`, `+=` or `-=` at least once; and is never used with another compound
operator (such as `*=`) or assigned inside a larger expression. Because the field is private, every use is in the class
being visited.

## DoubleCheckedLockingShouldAssignLast (S3064)

**Bug.** In double-checked locking the outer check reads the field without the lock. With `instance = new Config();
instance.load();`, another thread can pass the outer check and use the object before `load()` runs, even if the field is
`volatile`.

**Fix.** Inside the inner `if (field == null)`, the assignment becomes a local declaration `Type fieldLocal = <value>;`
(typed as the field's declaration writes it), the later statements use `fieldLocal` instead of the field, and
`field = fieldLocal;` is added as the last statement.

**Detection and limits.** The block must be the then-part of an inner null check inside a `synchronized` statement that is
the only content of an outer null check, with no `else`, of the same field. The block is left alone when the assignment is
already last, when nothing after it uses the field, or when anything after it returns, throws, breaks, continues, holds a
lambda, or assigns the field again, since moving the assignment would then change behaviour.

## OverridesOfSynchronizedMethodsShouldBeSynchronized (S3551)

`synchronized` is not inherited, so an override without it races with callers that rely on the superclass's lock. The
recipe adds `synchronized` (through `MethodModifiers.add`, in conventional modifier order) to a non-static method with a
body whose overridden method, found with `TypeUtils.findOverriddenMethod`, has the synchronized flag. Static methods
and abstract or interface methods are skipped.

## GettersAndSettersShouldBeSynchronizedInPairs (S2886)

A synchronized setter with an unsynchronized getter, or the other way round, gives no visibility guarantee. In each class
the recipe pairs simple accessors by field: a getter is a non-static `getX`/`isX` with no parameters whose only statement is
`return field;` or `return this.field;`, and a setter is a non-static `setX` with one parameter whose only statement assigns
that parameter to a field. When exactly one of a pair is `synchronized`, the other becomes `synchronized` too. Accessors that
do more, take extra parameters, are static, or have no partner are left alone.

## ReadObjectShouldNotBeSynchronized (S2675)

`readObject` runs on an object still being deserialized, which no other thread can see, so its lock is never contended and
only suggests the class is thread-safe. The recipe removes `synchronized` from a method named `readObject` with one
`java.io.ObjectInputStream` parameter; other `readObject` overloads keep it.

## ScheduledThreadPoolMaximumSizeShouldNotBeSet (S9132)

A `ScheduledThreadPoolExecutor` has an unbounded queue and never grows past its core size, so `setMaximumPoolSize` reads as
if the pool scales under load and never does. The recipe deletes `setMaximumPoolSize(..)` statements whose receiver's type
is assignable to `ScheduledThreadPoolExecutor`. The same call on a plain `ThreadPoolExecutor` stays.

## Tests

`ConcurrencyTest` covers both recipes: the classic double-checked locking singleton plus a `this.field`/`null == field`
variant, the cases that must be left alone (already volatile, single check, different fields, an `else`, `!= null`), a nested
class, the three supported types including `Owner.field` reads from a static method, every ineligible field kind, and the
`FixSilentConcurrencyBugs` composite loaded from YAML. `SynchronizationTest` covers the six SonarQube recipes, each with a
case that is changed and the cases it must leave alone, such as `*=` on a volatile counter, a double-checked block that
returns or reassigns the field, accessors that do more than get or set, a `readObject` overload, and `setMaximumPoolSize`
on a plain `ThreadPoolExecutor`. `SonarRecipeMetadataTest` checks each SonarQube recipe's tag.

## Related pages

- [Shared helpers](../architecture/shared-helpers.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
- [Architecture overview](../architecture/overview.md)
