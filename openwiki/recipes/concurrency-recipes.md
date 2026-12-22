---
type: recipe-family
title: Concurrency recipes
description: DoubleCheckedLockingFieldsMustBeVolatile and StaticFormatsAndCalendarsMustBeThreadLocal, which fix code that is correct on one thread but silently returns wrong results under concurrent load; how each detects its pattern, what it leaves alone, and why it differs from the transtator fix it replaces.
tags: [recipes, concurrency, transtator, volatile, threadlocal]
verified:
  - by: openwiki/0.8.0
    at: 2026-12-22T00:02:10.492Z
sources:
  - id: openwiki-source-ddd4dbc444bd33a086d71f3b
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/DoubleCheckedLockingFieldsMustBeVolatile.java
  - id: openwiki-source-67e9440bd9fe578dee46222e
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/StaticFormatsAndCalendarsMustBeThreadLocal.java
  - id: openwiki-source-53773fd00fa7cea27a2b5e2e
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/ConcurrencyTest.java
generated: { by: "claude-code", at: "2026-12-22T00:02:10.492Z" }
---

# Concurrency recipes

Both recipes are in the `FixSilentConcurrencyBugs` composite, which `FixSilentBugs` runs. They reimplement the transtator
rules `DoubleCheckedLockingFix` and `NotThreadSafeNotStatic`, keeping each rule's intent but choosing a fix that is correct in
more situations.

## DoubleCheckedLockingFieldsMustBeVolatile

**Bug.** Double-checked locking reads the field once without the lock. Unless the field is `volatile`, the Java memory model
allows another thread to see the field assigned before the object it refers to is fully constructed.

**Fix.** Adds `volatile` to the field, through `FieldModifiers.add`, so it lands in conventional order (`private static
volatile`). transtator instead made the whole method `synchronized`, which is correct but takes the lock on every call and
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

**Not detected.** The local-variable form of the idiom (`Foo result = field; if (result == null) ...`), and a field that is
used after the assignment inside the lock to finish initialising the object, which stays unsafe even with `volatile`.

## StaticFormatsAndCalendarsMustBeThreadLocal

**Bug.** `SimpleDateFormat`, `DecimalFormat`, `MessageFormat` and every other `java.text.Format`, and `Calendar`, keep
working state in instance fields. A static one is shared by every thread, and concurrent calls corrupt each other's results
without throwing.

**Fix.** The declaration becomes `ThreadLocal<Type> name = ThreadLocal.withInitial(() -> <original initializer>)`, keeping
its modifiers, and every read of the field (`name`, `this.name` or `Owner.name`) becomes `name.get()`. transtator removed
`static` instead; that still shares the object between threads whenever the class has a single instance, as a Spring bean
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

## Tests

`ConcurrencyTest` covers both recipes: the transtator double-checked locking example plus a `this.field`/`null == field`
variant, the cases that must be left alone (already volatile, single check, different fields, an `else`, `!= null`), a nested
class, the three supported types including `Owner.field` reads from a static method, every ineligible field kind, and the
`FixSilentConcurrencyBugs` composite loaded from YAML.

## Related pages

- [Shared helpers](../architecture/shared-helpers.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
- [Architecture overview](../architecture/overview.md)
