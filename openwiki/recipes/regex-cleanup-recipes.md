---
type: recipe-family
title: Regex cleanup recipes
description: The SimplifyRegularExpressions group, nine SonarQube cleanup recipes that rewrite regex string literals into simpler forms matching the same text; how the RegexLiterals base class finds and rewrites literals, how the Regex parser refuses syntax it does not understand, and the checks that keep every rewrite equivalent.
tags: [recipes, sonarqube, rspec, regex, cleanup]
sources:
  - id: openwiki-source-ea9450ac321e88c03bcf8804
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/DuplicateCharactersInRegexClassesShouldBeRemoved.java
  - id: openwiki-source-9f129cb0dd68757d7100fd16
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/EmptyRegexGroupsShouldBeRemoved.java
  - id: openwiki-source-6ee857ed3c60288ec3f5fd0b
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RedundantRegexAlternativesShouldBeRemoved.java
  - id: openwiki-source-87cd5924804fa11595725c26
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/Regex.java
  - id: openwiki-source-753609f27196c06f51036e0f
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RegexLiterals.java
  - id: openwiki-source-b470b11a6b50c53206ca07bc
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RegexQuantifiersAndClassesShouldBeConcise.java
  - id: openwiki-source-6a3f209820cd68678523ab3e
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/RegexSplicing.java
  - id: openwiki-source-3927ac0f2af852abf5a83673
    resource: repo://src/main/java/com/ldiamond/fixsilentbugs/SingleCharacterClassesShouldBeReplaced.java
  - id: openwiki-source-b5d32f2dc9c9279557733426
    resource: repo://src/main/resources/META-INF/rewrite/fix-silent-bugs.yml
  - id: openwiki-source-7694891eb2aac717c5b802ac
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RegexParserTest.java
  - id: openwiki-source-db5cf93e7e469cf1c39bce35
    resource: repo://src/test/java/com/ldiamond/fixsilentbugs/RegexSimplificationsTest.java
generated: { by: "claude-code", at: "2026-12-30T01:50:47.327Z" }
verified:
  - by: openwiki/0.8.0
    at: 2026-12-30T14:35:13.253Z
---

# Regex cleanup recipes

`SimplifyRegularExpressions`, in `META-INF/rewrite/fix-silent-bugs.yml`, runs nine recipes. Each fixes one
[SonarQube Java rule](https://rules.sonarsource.com/java/) about a regular expression that can be written more simply, and
returns that rule's id, such as `RSPEC-S6396`, from `getTags`.

These are **cleanups, not bug fixes**: every rewrite matches exactly the same text as the regex it replaces. So the group is
not part of `FixSilentBugs`. `CodeCleanups` runs it after its own recipes and before `RemoveRedundantJavaCode`, and a
consumer can also activate `SimplifyRegularExpressions` on its own.

## Recipes

| Recipe | Rule | Before | After |
|---|---|---|---|
| `RedundantRegexQuantifiersShouldBeRemoved` | S6396 | `a{1}`, `a{1,1}` | `a` |
| `RegexQuantifiersAndClassesShouldBeConcise` | S6353 | `{0,}`, `{1,}`, `{0,1}`, `{n,n}`, `[0-9]`, `[^0-9]`, `[a-zA-Z0-9_]`, `[^a-zA-Z0-9_]` | `*`, `+`, `?`, `{n}`, `\d`, `\D`, `\w`, `\W` |
| `SingleCharacterClassesShouldBeReplaced` | S6397 | `[a]`, `[.]`, `[\d]` | `a`, `\.`, `\d` |
| `SuperfluousNonCapturingGroupsShouldBeRemoved` | S6395 | `(?:ab)c`, or a group that is a whole alternative | `abc` |
| `EmptyRegexGroupsShouldBeRemoved` | S6331 | `a(?:)b` | `ab` |
| `DuplicateCharactersInRegexClassesShouldBeRemoved` | S5869 | `[aab]`, `[0-95]` | `[ab]`, `[0-9]` |
| `SingleCharacterAlternationsShouldBeClasses` | S6035 | `a\|b\|c`, `(?:x\|y)` | `[abc]`, `[xy]` |
| `RepeatedRegexSpacesShouldUseQuantifier` | S6326 | three spaces in a row | ` {3}` |
| `RedundantRegexAlternativesShouldBeRemoved` | S5855 | `cat\|dog\|cat` | `cat\|dog` |

`CaseInsensitiveRegexShouldUseUnicodeCase` (S5866) also reads regex literals, but it changes what a regex matches, so it is
a bug fix in `FixSilentComparisonAndValueBugs`. See [Comparison and value recipes](comparison-and-value-recipes.md).

## How a literal is rewritten

All nine extend the package-private abstract class `RegexLiterals`, and each only implements
`rewrite(Regex.Alternation, Set<String> flags)`. `RegexLiterals` does the rest:

1. **The call.** A regex counts only when it is the first argument of `Pattern.compile` (with or without flags),
   `Pattern.matches`, `String.matches`, `split` (both overloads), `replaceAll` or `replaceFirst`. `String.replace` and
   other methods that take plain text are never touched.
2. **The flags.** For `Pattern.compile(regex, flags)`, the flags must be `0`, `Pattern` constants (qualified or statically
   imported), or a `|` of them, possibly in parentheses. Anything else, such as a variable, means the flags can't be read
   and the call is left alone. `LITERAL` and `COMMENTS` change how the regex is read, so a call with either is skipped.
3. **The literal.** Only an ordinary double-quoted string literal is rewritten. Text blocks, literals written with `\u`
   escapes, concatenations, variables and regexes with the inline comments flag `(?x)` are left alone.
4. **Parse, and check the round trip.** `Regex.parse` must succeed, and printing the result must give back exactly the
   original regex. Otherwise the literal is left alone.
5. **Rewrite, and check it compiles.** The recipe's `rewrite` runs on the parsed regex. If the printed result is unchanged,
   or `Pattern.compile` rejects it, the literal is left alone.
6. **Write the new literal.** `javaString` escapes the new regex back into Java source.

## The Regex parser

`Regex` is a small parser and printer for the parts of `java.util.regex` syntax these recipes rewrite. It reads an
expression into records:

- an `Alternation` of `Sequence`s separated by `|`;
- each `Sequence` is a list of `Term`s, an `Atom` and the quantifier written after it;
- an `Atom` is a `Literal` (one character, with its code point), a `CharClass` of `ClassItem`s, a `Group` (capturing,
  non-capturing, lookaround, named or inline-flag) holding an `Alternation`, or `Other` for anything else, such as `.`, `^`,
  `\d`, `\b` or a back reference `\1`.

Its rule is to refuse what it doesn't fully understand. `parse` returns null for `\Q..\E`, nested or intersected character
classes (`[a[b]]`, `[a&&b]`), reversed ranges, `\x41`, `\u0041`, octal and control escapes, named characters, incomplete
groups, quantifiers on nothing and a `\p` or `\P` with no property name after it. Any of these means the regex stays as
written.

`Regex.transform` and `Regex.transformTerms` apply a rewrite to every alternation or term, innermost first. That's how one
recipe reaches groups nested at any depth.

## Keeping rewrites equivalent

On top of the compile check, some recipes add a stricter check:

- **Character classes are compared character by character.** `RegexLiterals.sameCharacters` compiles the old and new class
  under the call's `CASE_INSENSITIVE`, `UNICODE_CASE` and `UNICODE_CHARACTER_CLASS` flags. It then tests every character
  of the Basic Multilingual Plane against both. `RegexQuantifiersAndClassesShouldBeConcise`,
  `SingleCharacterClassesShouldBeReplaced` and `DuplicateCharactersInRegexClassesShouldBeRemoved` only make the change when
  the two match the same characters. `RegexQuantifiersAndClassesShouldBeConcise` also leaves classes alone under
  `UNICODE_CHARACTER_CLASS` or the inline `(?U)`, which widen `\d` and `\w` to other scripts.
- **Group numbers stay the same.** `EmptyRegexGroupsShouldBeRemoved` removes only non-capturing groups, since removing an
  empty capturing group would renumber the groups after it. `RedundantRegexAlternativesShouldBeRemoved` keeps a repeated
  alternative that contains a capturing group. `SingleCharacterAlternationsShouldBeClasses` keeps a capturing group's
  parentheses around the new class.
- **Back references keep their meaning.** `RegexSplicing.splice`, used by the two group-removing recipes, replaces an
  unquantified non-capturing group with its contents. It won't do this when the result would join a back reference to a
  digit that follows, turning `\1` and `0` into `\10`.

## Tests

- **`RegexParserTest`** checks the parser on its own:
  - a list of regexes that must print back exactly as written;
  - a list of syntax it must refuse;
  - the structure it reads, and the code points of literals;
  - which groups are capturing, and inline flag lookup;
  - escaping, `sameCharacters` under flags, and `javaString`.
- **`RegexSimplificationsTest`** runs each recipe on examples it must change and examples it must leave alone. It also
  covers the shared behaviour of `RegexLiterals`: non-literal regexes, unreadable flags, `\Q..\E`, Unicode escapes,
  `String.replace`, and flags combined with `|`, parentheses and static imports.

`SonarRecipeMetadataTest` checks that each recipe returns exactly one `RSPEC-` tag. See
[Recipe tests and mutation testing](../testing/recipe-tests.md).

## Adding a regex recipe

Extend `RegexLiterals` and implement only `rewrite`. Build the new regex from the parsed records with
`Regex.transform`/`transformTerms`, and leave the matching of calls, flags and literals, and the compile check, to the base
class. Use `sameCharacters` when changing a character class, and keep capturing groups where they are. Add the recipe to
`SimplifyRegularExpressions` in `fix-silent-bugs.yml`, give it its `RSPEC-` tag, and add a README row and example (see
[Adding or changing a recipe](../workflows/adding-a-recipe.md)).

## Related pages

- [Comparison and value recipes](comparison-and-value-recipes.md), including the regex bug fixes
- [Redundant code recipes](redundant-code-recipes.md), the other SonarQube cleanup group run by `CodeCleanups`
- [Annotation cleanup recipes](annotation-cleanup-recipes.md) and [Field modifier recipes](field-modifier-recipes.md), the
  other `CodeCleanups` recipes
- [Shared helpers](../architecture/shared-helpers.md)
- [Architecture overview](../architecture/overview.md)
