---
type: recipe-family
title: Comparison and value recipes
description: The FixSilentComparisonAndValueBugs group, eleven recipes that each fix one SonarQube Java rule about code that compiles and usually works but gives wrong answers for some inputs; what each matches, what it leaves alone, and the behaviour each fix changes on purpose.
tags: [recipes, sonarqube, rspec, comparisons, regex, bugs]
sources:
  - id: openwiki-source-5a7023311b8e75aef3e9bc91
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/BareDotShouldNotBeUsedAsRegex.java
  - id: openwiki-source-d0fde33e0565280ceaf11c88
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/BigDecimalEqualsShouldBeCompareTo.java
  - id: openwiki-source-c8efde294ba13b8e0ebc4daa
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CaseInsensitiveRegexShouldUseUnicodeCase.java
  - id: openwiki-source-4b84f771f39da8553834e2f1
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CompareToResultsShouldNotBeCheckedForSpecificValues.java
  - id: openwiki-source-75fa61aa58e448a6b95ee9ec
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CompareToShouldNotReturnIntegerMinValue.java
  - id: openwiki-source-c5d8e6cce8ac9e1a14a8bdf7
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/CreatedExceptionsShouldBeThrown.java
  - id: openwiki-source-90d10a895cca380a2427ca0d
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/Enclosing.java
  - id: openwiki-source-07de0463add6fb260a19315d
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/HardCodedMathConstantsShouldUseMathFields.java
  - id: openwiki-source-59a364f025f1d3b2876b3091
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ImmutableCollectionFactoriesShouldNotHaveDuplicates.java
  - id: openwiki-source-843e7a2a357e111081ff62a8
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/PipeAndFileSeparatorShouldBeQuotedInRegex.java
  - id: openwiki-source-857010003892978e9c554c07
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RandomIntegersShouldUseNextInt.java
  - id: openwiki-source-a8039b862c517ffd0425b130
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/ToStringShouldNotReturnNull.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-db5cf93e7e469cf1c39bce35
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RegexSimplificationsTest.java
generated: { by: "claude-code", at: "2026-12-27T02:25:51.205Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-28T15:26:13.735Z
---

# Comparison and value recipes

`FixSilentComparisonAndValueBugs`, in `META-INF/rewrite/fix-silent-bugs.yml`, runs eleven recipes. `FixSilentBugs` runs the
group, so a consumer who activates the top-level recipe gets all of them. Each recipe fixes one
[SonarQube Java rule](https://rules.sonarsource.com/java/) that had no OpenRewrite or Moderne recipe, and returns that
rule's id, such as `RSPEC-S2200`, from `getTags`.

The code these rules report compiles, runs and passes most tests. It goes wrong only for some inputs: a `String` comparison
that returns -2, a `BigDecimal` with a different scale, a Windows file separator. Every fix in the group therefore
**changes behaviour on purpose**, to what the code evidently meant. That is the difference from the cleanups in
`CodeCleanups`, which never change what the code does.

None of the eleven has a `UsesType` or `UsesMethod` precondition. Each checks the method, type or literal at the node it
visits, using OpenRewrite type attribution, so a project's own class named `Random` or `BigDecimal` is not touched.

## Comparisons

| Recipe | Rule | Matches | Fix |
|---|---|---|---|
| `CompareToResultsShouldNotBeCheckedForSpecificValues` | S2200 | `==` or `!=` between a `Comparable.compareTo` or `Comparator.compare` call (including overrides) and the literal `1` or `-1`, on either side | `== 1` → `> 0`, `== -1` → `< 0`, `!= 1` → `<= 0`, `!= -1` → `>= 0` |
| `CompareToShouldNotReturnIntegerMinValue` | S2167 | `return Integer.MIN_VALUE;` (qualified or statically imported) directly in a method named `compareTo` with one parameter or `compare` with two, returning `int` | `return -1;` |
| `BigDecimalEqualsShouldBeCompareTo` | S9351 | `a.equals(b)` where `equals` is `BigDecimal`'s and `b` is typed `BigDecimal` | `a.compareTo(b) == 0`, in parentheses when the call sits inside a unary, binary, cast, `instanceof`, field access or as the target of another call |

`compareTo` promises only the sign of its result. `String`, `BigInteger` and many hand-written comparators return other
values, so a check for exactly 1 or -1 is false for some inputs that really are greater or smaller.

`Integer.MIN_VALUE` is wrong for a different reason: callers reverse an order by negating a comparison, and
`-Integer.MIN_VALUE` is still `Integer.MIN_VALUE`. `-1` means the same and survives negation. Only a `return` whose whole value is `MIN_VALUE` is changed; one inside a
ternary such as `a < b ? -1 : MIN_VALUE` is left alone. `Enclosing.method` makes sure a
`return` inside a lambda or anonymous class in the method is left alone, and `Enclosing.isMethod` recognises the method by
name, return type and parameter count, without resolving the `Comparable` or `Comparator` it implements (see
[Shared helpers](../architecture/shared-helpers.md#enclosing)).

`BigDecimal.equals` compares scale as well as value, so 2.0 does not equal 2.00. After the fix, values that differ only in
scale compare as equal. One behaviour gets worse: `compareTo` throws a `NullPointerException` for a null argument where
`equals` returned `false`. A `null` literal argument has no `BigDecimal` type, so it is never matched; a variable that may
be null is, and the README tells users to check that case. `Objects.equals(a, b)` is not a `BigDecimal.equals` call and is
left alone.

## Values

| Recipe | Rule | Matches | Fix |
|---|---|---|---|
| `ImmutableCollectionFactoriesShouldNotHaveDuplicates` | S9361 | `Set.of(..)` with a repeated element, `Map.of(..)` with a repeated key-value pair | Removes the repeats and points the call at the overload with the new argument count |
| `ToStringShouldNotReturnNull` | S2225 | `return null;` directly in a non-static `String toString()` with no parameters | `return "";` |
| `CreatedExceptionsShouldBeThrown` | S3984 | A statement that only creates a `RuntimeException` or `Error` (no anonymous body), when it is the last statement of a block or the whole body of an `if` or `else` | Adds `throw` |
| `RandomIntegersShouldUseNextInt` | S2140 | `(int) (r.nextDouble() * n)` or `nextFloat()`, either operand order, where `r` is a `java.util.Random` or subclass and `n` is a positive `int` literal | `r.nextInt(n)` |
| `HardCodedMathConstantsShouldUseMathFields` | S9133 | A `double` literal whose digits are the start of π with at least two decimals (`3.14`) or of e with at least three (`2.718`); a `d`/`D` suffix is allowed | `Math.PI` or `Math.E` |

`Set.of` and `Map.of` throw `IllegalArgumentException` for a duplicate, usually in a static initializer, so the class fails
to load far from the typo. Only literals, variables and fields (including chains such as `Codes.EU.code`) count as
duplicates, because only they give the same value every time; two calls to the same method might not. A `Map.of` key
repeated with a *different* value is left alone, since which value was meant can't be known. `Set.of(array)`, which passes
an array to the varargs overload, is skipped because its elements aren't visible.

`ToStringShouldNotReturnNull` changes `"Hello " + user` from printing `Hello null` to printing `Hello `, and stops
`user.toString().trim()` throwing far from the method at fault.

`CreatedExceptionsShouldBeThrown` leaves checked exceptions alone, since throwing one would need a `throws` clause, and
leaves statements that are followed by others, which a `throw` would make unreachable. Either case would stop the code
compiling.

`RandomIntegersShouldUseNextInt` removes a small bias: rounding in the multiplication makes some results slightly more
likely, while `nextInt(n)` is exactly uniform. Bounds that are variables are left alone, because `nextInt` throws for a bound
of zero or less where the cast returned 0. Code that relies on a seeded `Random` producing a fixed sequence gets different
numbers after the fix, since `nextInt` consumes the generator differently from `nextDouble`.

`HardCodedMathConstantsShouldUseMathFields` makes every result that used the literal slightly different, and more precise.
Rounded values such as `3.1416` (π's digits are `3.14159…`), `float` literals, and literals with an exponent or `_` are left
alone.

## Regular expressions

| Recipe | Rule | Matches | Fix |
|---|---|---|---|
| `BareDotShouldNotBeUsedAsRegex` | S9353 | The literal `"."` as the first argument of `String.split`, `replaceAll` or `replaceFirst` | `"\\."` |
| `PipeAndFileSeparatorShouldBeQuotedInRegex` | S2639 | The literal `"\|"`, or `File.separator` on its own, as the first argument of the same methods | `"\\|"`, or `Pattern.quote(File.separator)` with an import of `java.util.regex.Pattern` |
| `CaseInsensitiveRegexShouldUseUnicodeCase` | S5866 | A regex string literal containing a letter outside ASCII, passed to `Pattern.compile`, `Pattern.matches`, `String.matches`, `split`, `replaceAll` or `replaceFirst`, that is case-insensitive through `CASE_INSENSITIVE` or an inline `(?i)` | Adds `\| Pattern.UNICODE_CASE` to the flags, or `u` after the `i` of each inline flag group |

`"."` matches any character, so `"a.b.c".split(".")` returns an empty array. `"|"` is an empty alternation, so
`split("|")` splits between every character. `File.separator` is `"\"` on Windows, an incomplete escape: the code works on
Linux and macOS and throws `PatternSyntaxException` only on Windows. Both recipes use `RegexArguments` for the list of
methods and for building the escaped literal (see [Shared helpers](../architecture/shared-helpers.md#regexarguments)).
`String.replace` and `contains` take plain text, so they are never changed. `File.separator` is only quoted when it is the
whole argument; inside a concatenation it is left alone.

Without `UNICODE_CASE`, `CASE_INSENSITIVE` folds only ASCII letters, so `Pattern.compile("café", CASE_INSENSITIVE)`
matches `CAFé` but not `CAFÉ`. `CaseInsensitiveRegexShouldUseUnicodeCase` uses the call list and
flag reading of `RegexLiterals`, the base of the [regex cleanup recipes](regex-cleanup-recipes.md), but is not a cleanup:
it changes what the regex matches. Flags it can't read, `UNICODE_CASE` or `UNICODE_CHARACTER_CLASS` already set, text
blocks and literals written with `\u` escapes are left alone.

## Tests

The recipes are tested in four classes, each with positive cases and a test of what must be left alone:

- **`ComparisonsTest`:** both `compareTo` recipes and `BigDecimalEqualsShouldBeCompareTo`, including `compare` in a
  `Comparator`, a statically imported `MIN_VALUE`, `MIN_VALUE` in a ternary, `Objects.equals` and `equals` on other types.
- **`ValuesTest`:** the five value recipes, including `Map.of` keys repeated with different values, `List.of`,
  `Set.of(array)`, repeated method calls, checked exceptions, anonymous exception subclasses, statements followed by
  others, variable bounds, a `long` cast, and rounded or `float` constants.
- **`RegexArgumentsTest`:** `BareDotShouldNotBeUsedAsRegex` and `PipeAndFileSeparatorShouldBeQuotedInRegex`, including
  already escaped patterns, `String.replace`, and `File.pathSeparator`.
- **`RegexSimplificationsTest`:** `CaseInsensitiveRegexShouldUseUnicodeCase`, including inline flags and regexes that
  are ASCII-only or already Unicode-aware, alongside the regex cleanup recipes.

No test runs the `FixSilentComparisonAndValueBugs` composite itself. See [Recipe tests](../testing/recipe-tests.md).

## Related pages

- [Architecture overview](../architecture/overview.md)
- [Shared helpers](../architecture/shared-helpers.md)
- [Regex cleanup recipes](regex-cleanup-recipes.md)
- [Recipe tests and mutation testing](../testing/recipe-tests.md)
- [Adding or changing a recipe](../workflows/adding-a-recipe.md)
