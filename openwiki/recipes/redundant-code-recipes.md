---
type: recipe-family
title: Redundant code recipes
description: The RemoveRedundantJavaCode group, nine SonarQube cleanup recipes run by CodeCleanups that remove declarations and syntax repeating what Java already implies, such as generated record members, permits clauses, extends Object and break at the end of an arrow case; what each removes and what each leaves alone.
tags: [recipes, sonarqube, rspec, cleanup, records, sealed]
sources:
  - id: openwiki-source-6586744b92bcce05b900f1b3
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ArrayInitializersShouldUseShorthand.java
  - id: openwiki-source-29996d17afddad6dd9f979dd
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ArrowCasesShouldNotEndWithBreak.java
  - id: openwiki-source-13aca106d4b3449921e4a894
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/FloatLiteralsShouldNotBeCastFromDouble.java
  - id: openwiki-source-c65f4a7061154f61cb80603a
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/PermitsShouldBeOmittedForSubclassesInTheSameFile.java
  - id: openwiki-source-7fc5e1aa1d3228443f63bf76
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/QualifiedThisShouldNotBeUsedUnnecessarily.java
  - id: openwiki-source-efa86353d090f384779a2a83
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RecordsShouldNotSetSerialVersionUidToZero.java
  - id: openwiki-source-db8cc4f13d7293a8694adca2
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RedundantAbstractMethodsShouldBeRemoved.java
  - id: openwiki-source-3c2e2ef3a4d6e6ac381ebb08
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RedundantRecordMembersShouldBeRemoved.java
  - id: openwiki-source-abb04fd2b8260acc909190a4
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RedundantSupertypesShouldBeRemoved.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-35b133193f49fd79488b6952
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RedundantJavaCodeTest.java
  - id: openwiki-source-73ef383ebe0087a8d499c07c
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/SonarRecipeMetadataTest.java
generated: { by: "claude-code", at: "2026-12-30T01:50:47.327Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-30T14:35:13.253Z
---

# Redundant code recipes

`RemoveRedundantJavaCode`, in `META-INF/rewrite/fix-silent-bugs.yml`, runs nine recipes. Each fixes one
[SonarQube Java rule](https://rules.sonarsource.com/java/) about code that says again what the language already provides,
and returns that rule's id, such as `RSPEC-S6207`, from `getTags`.

These are **cleanups, not bug fixes**: the code behaves the same after the change, it is only shorter. So the group is not
part of `FixSilentBugs`. `CodeCleanups` runs it as its last entry, after `SimplifyRegularExpressions`, and a consumer can
also activate `RemoveRedundantJavaCode` on its own.

## Recipes

| Recipe | Rule | Removes | Leaves alone |
|---|---|---|---|
| `RedundantRecordMembersShouldBeRemoved` | S6207 | An empty compact constructor, a canonical constructor that only assigns each component to `this.component`, and a public no-argument accessor that only returns its component | Members with comments or with annotations other than `@Override`, constructor parameters with annotations, and records whose components are not plain declarations |
| `PermitsShouldBeOmittedForSubclassesInTheSameFile` | S6217 | The `permits` clause of a sealed class or interface | A clause that lists any type not declared in the same source file |
| `RecordsShouldNotSetSerialVersionUidToZero` | S6219 | `static final long serialVersionUID = 0L` in a record | The field in ordinary classes, other values, and a declaration with a comment |
| `ArrowCasesShouldNotEndWithBreak` | S6205 | The unlabeled `break;` that ends the block of a `case X -> { ... }` | Colon-style cases, labeled breaks, and a `break` with a comment |
| `FloatLiteralsShouldNotBeCastFromDouble` | S9386 | `(float) 1.5`, written as `1.5f` | A literal whose `float` value would differ from the cast's, because rounding to `double` first moves it |
| `ArrayInitializersShouldUseShorthand` | S9439 | `new T[]` in `T[] a = new T[]{...}` | Declarations using `var`, and arrays of a different type than the declaration, such as `Object[] values = new String[]{...}` |
| `QualifiedThisShouldNotBeUsedUnnecessarily` | S9434 | `Outer.this` inside `Outer`'s own code, written as `this` | `Outer.this` in an inner or anonymous class, where it reaches the enclosing instance |
| `RedundantAbstractMethodsShouldBeRemoved` | S3038 | An abstract method of an abstract class that redeclares an interface method with the same return type and thrown exceptions | Declarations with comments or with annotations other than `@Override`, and abstract methods that override a class rather than an interface |
| `RedundantSupertypesShouldBeRemoved` | S1939 | `extends Object`, and an interface in `implements` (or in an interface's `extends`) that the superclass or another listed interface already has | Interfaces that nothing else in the declaration provides |

## Why each one is safe

Every recipe removes something only when the compiler would produce the same thing without it.

- **Records.** The compiler generates a canonical constructor that assigns each component and an accessor that returns it,
  so `RedundantRecordMembersShouldBeRemoved` checks the parameters match the components in name, type and order, that each
  component is assigned exactly once from the parameter of the same name, and that an accessor is public, takes no
  arguments, has the component's type and only returns the field. Record serialization uses `0L` when `serialVersionUID`
  is absent, which is why `RecordsShouldNotSetSerialVersionUidToZero` removes only that value.
- **Sealed types.** When `permits` is omitted, Java permits the subclasses declared in the same file.
  `PermitsShouldBeOmittedForSubclassesInTheSameFile` first collects every type declared in the compilation unit, and keeps
  the clause if any permitted type is missing from that set.
- **Arrow cases** cannot fall through, so a trailing `break` does nothing.
- **Float literals.** `FloatLiteralsShouldNotBeCastFromDouble` compares the bits of `Float.parseFloat(digits)` with those
  of `(float) Double.parseDouble(digits)` and only rewrites when they are equal, so the value never changes.
- **Array initializers.** The declaration already gives the type, so the shorthand builds the same array; the recipe checks
  the declared type and the array's type are the same, and that no dimension has a size.
- **Qualified `this`.** The recipe walks up from `Outer.this` and stops at the first class declaration or anonymous class.
  It rewrites only when that first class is `Outer` itself.
- **Abstract methods and supertypes.** An abstract class inherits its interfaces' abstract methods, and a class already
  implements every interface of its superclass and of the interfaces it lists. `RedundantSupertypesShouldBeRemoved` keeps
  the surrounding spacing of the `implements` list when it drops entries, and removes the keyword when none are left.

`RedundantSupertypesShouldBeRemoved` has one visible effect: `Class.getInterfaces()` no longer lists a removed interface
directly. Its description says so, since only code that reflects on declared interfaces would notice.

None of the nine uses a precondition; each checks the node it visits.

## Tests

`RedundantJavaCodeTest` covers all nine with before-and-after tests, several of whose samples also hold code that must stay as it is.
Record members, `permits` and abstract methods also have a separate test of code they must leave alone, such as permitted
subclasses in another file or abstract methods that override a class. `SonarRecipeMetadataTest`
checks each recipe's `RSPEC` tag, display name and description. No test runs `RemoveRedundantJavaCode` itself: it is
loaded only through the `CodeCleanups` composite test in `FieldModifiersTest`, whose samples contain none of this code.

## Related pages

- [Regex cleanup recipes](regex-cleanup-recipes.md), the other SonarQube cleanup group run by `CodeCleanups`
- [Annotation cleanup recipes](annotation-cleanup-recipes.md)
- [Architecture overview](../architecture/overview.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
