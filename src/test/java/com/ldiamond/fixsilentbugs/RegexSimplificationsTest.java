package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Recipe;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RegexSimplificationsTest implements RewriteTest {

    private void changes(Recipe recipe, String before, String after) {
        rewriteRun(spec -> spec.recipe(recipe), java(wrap(before), wrap(after)));
    }

    private void leaves(Recipe recipe, String... regexes) {
        StringBuilder body = new StringBuilder();
        for (String regex : regexes) {
            body.append("        Pattern.compile(").append(regex).append(");\n");
        }
        rewriteRun(spec -> spec.recipe(recipe), java(
          "import java.util.regex.Pattern;\n\nclass Patterns {\n    void compile() {\n" + body + "    }\n}\n"));
    }

    private static String wrap(String statements) {
        return "import java.util.regex.Pattern;\n\nclass Patterns {\n    void compile(String s) {\n" +
               statements.indent(8) + "    }\n}\n";
    }

    @DocumentExample
    @Test
    void redundantQuantifiersAreRemoved() {
        changes(new RedundantRegexQuantifiersShouldBeRemoved(),
          """
            Pattern.compile("ab{1}c");
            s.matches("(?:ab){1,1}?");
            """,
          """
            Pattern.compile("abc");
            s.matches("(?:ab)");
            """);
        leaves(new RedundantRegexQuantifiersShouldBeRemoved(), "\"a{2}\"", "\"a{1,2}\"", "\"\\\\{1}\"");
    }

    @DocumentExample
    @Test
    void quantifiersAndClassesBecomeConcise() {
        changes(new RegexQuantifiersAndClassesShouldBeConcise(),
          """
            Pattern.compile("a{0,}b{1,}c{0,1}?d{3,3}");
            s.split("[0-9]+");
            s.replaceAll("[^0-9]", "");
            s.matches("[_a-zA-Z0-9]+[^A-Z_a-z0-9]");
            """,
          """
            Pattern.compile("a*b+c??d{3}");
            s.split("\\\\d+");
            s.replaceAll("\\\\D", "");
            s.matches("\\\\w+\\\\W");
            """);
        leaves(new RegexQuantifiersAndClassesShouldBeConcise(), "\"a{2,}\"", "\"[0-8]\"", "\"[a-z0-9]\"",
          "\"(?U)[0-9]\"", "\"[0-9]\", Pattern.UNICODE_CHARACTER_CLASS", "\"[0-9]\", Pattern.LITERAL");
    }

    @DocumentExample
    @Test
    void singleCharacterClassesAreReplaced() {
        changes(new SingleCharacterClassesShouldBeReplaced(),
          """
            Pattern.compile("[a]b[.]c[\\\\d]");
            s.split("[|]");
            """,
          """
            Pattern.compile("ab\\\\.c\\\\d");
            s.split("\\\\|");
            """);
        leaves(new SingleCharacterClassesShouldBeReplaced(), "\"[^a]\"", "\"[ab]\"", "\"[a-c]\"");
    }

    @DocumentExample
    @Test
    void superfluousNonCapturingGroupsAreRemoved() {
        changes(new SuperfluousNonCapturingGroupsShouldBeRemoved(),
          """
            Pattern.compile("(?:abc)def");
            Pattern.compile("(?:cat|dog)");
            Pattern.compile("x(?:a(?:b)c)y");
            """,
          """
            Pattern.compile("abcdef");
            Pattern.compile("cat|dog");
            Pattern.compile("xabcy");
            """);
        leaves(new SuperfluousNonCapturingGroupsShouldBeRemoved(), "\"(?:ab)+\"", "\"x(?:a|b)y\"", "\"(ab)\"",
          "\"(a)\\\\1(?:0)\"", "\"(?i:ab)\"", "\"(?=ab)\"", "\"(?:)\"");
    }

    @DocumentExample
    @Test
    void emptyGroupsAreRemoved() {
        changes(new EmptyRegexGroupsShouldBeRemoved(),
          """
            Pattern.compile("a(?:)b");
            Pattern.compile("(?:)a|c(?:)");
            """,
          """
            Pattern.compile("ab");
            Pattern.compile("a|c");
            """);
        leaves(new EmptyRegexGroupsShouldBeRemoved(), "\"a(?:)*\"", "\"a()b\"", "\"(a)\\\\1(?:)0\"", "\"a(?!)\"");
    }

    @DocumentExample
    @Test
    void duplicateClassCharactersAreRemoved() {
        changes(new DuplicateCharactersInRegexClassesShouldBeRemoved(),
          """
            Pattern.compile("[aab]");
            Pattern.compile("[0-95]");
            Pattern.compile("[a-za-z_]");
            Pattern.compile("[^xyx]");
            """,
          """
            Pattern.compile("[ab]");
            Pattern.compile("[0-9]");
            Pattern.compile("[a-z_]");
            Pattern.compile("[^xy]");
            """);
        leaves(new DuplicateCharactersInRegexClassesShouldBeRemoved(), "\"[abc]\"", "\"[a-cd-f]\"", "\"[\\\\da]\"", "\"[aA]\"");
    }

    @DocumentExample
    @Test
    void singleCharacterAlternationsBecomeClasses() {
        changes(new SingleCharacterAlternationsShouldBeClasses(),
          """
            Pattern.compile("a|b|c");
            Pattern.compile("x(?:y|z)+");
            Pattern.compile("(\\\\.|-|\\\\t)");
            """,
          """
            Pattern.compile("[abc]");
            Pattern.compile("x[yz]+");
            Pattern.compile("([.\\\\-\\\\t])");
            """);
        leaves(new SingleCharacterAlternationsShouldBeClasses(), "\"ab|c\"", "\"a|b+\"", "\"a\"", "\"a|\\\\d\"");
    }

    @DocumentExample
    @Test
    void repeatedSpacesUseAQuantifier() {
        changes(new RepeatedRegexSpacesShouldUseQuantifier(),
          """
            Pattern.compile("a   b");
            s.split("x   +");
            """,
          """
            Pattern.compile("a {3}b");
            s.split("x {2} +");
            """);
        leaves(new RepeatedRegexSpacesShouldUseQuantifier(), "\"a b\"", "\"x  +\"", "\"[  ]\"", "\"(?x)a  b\"", "\"a  b\", Pattern.COMMENTS");
    }

    @DocumentExample
    @Test
    void repeatedAlternativesAreRemoved() {
        changes(new RedundantRegexAlternativesShouldBeRemoved(),
          """
            Pattern.compile("cat|dog|cat");
            Pattern.compile("x(?:ab|cd|ab)y");
            """,
          """
            Pattern.compile("cat|dog");
            Pattern.compile("x(?:ab|cd)y");
            """);
        leaves(new RedundantRegexAlternativesShouldBeRemoved(), "\"cat|dog\"", "\"(a)|(a)\"");
    }

    @Test
    void leavesRegexesThatAreNotLiteralsOrUseUnsupportedSyntax() {
        rewriteRun(
          spec -> spec.recipe(new RedundantRegexQuantifiersShouldBeRemoved()),
          java(
            """
              import java.util.regex.Pattern;

              class Patterns {
                  void compile(String s, int flags, String regex) {
                      Pattern.compile(regex + "a{1}");
                      Pattern.compile("a{1}", flags);
                      Pattern.compile("\\\\Qa{1}\\\\E");
                      Pattern.compile("\\u0061{1}");
                      s.replace("a{1}", "b");
                      Pattern.compile("[a{1}");
                  }
              }
              """
          )
        );
    }

    @Test
    void flagsCombinationsAreRead() {
        rewriteRun(
          spec -> spec.recipe(new RedundantRegexQuantifiersShouldBeRemoved()),
          java(
            """
              import java.util.regex.Pattern;

              import static java.util.regex.Pattern.MULTILINE;

              class Patterns {
                  void compile() {
                      Pattern.compile("a{1}", Pattern.CASE_INSENSITIVE | (MULTILINE));
                      Pattern.compile("b{1}", 0);
                      Pattern.matches("c{1}", "c");
                  }
              }
              """,
            """
              import java.util.regex.Pattern;

              import static java.util.regex.Pattern.MULTILINE;

              class Patterns {
                  void compile() {
                      Pattern.compile("a", Pattern.CASE_INSENSITIVE | (MULTILINE));
                      Pattern.compile("b", 0);
                      Pattern.matches("c", "c");
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void caseInsensitiveRegexesWithNonAsciiLettersUseUnicodeCase() {
        rewriteRun(
          spec -> spec.recipe(new CaseInsensitiveRegexShouldUseUnicodeCase()),
          java(
            """
              import java.util.regex.Pattern;

              class Patterns {
                  void compile(String s) {
                      Pattern.compile("café", Pattern.CASE_INSENSITIVE);
                      s.matches("(?i)straße");
                      s.matches("(?is:über)");
                  }
              }
              """,
            """
              import java.util.regex.Pattern;

              class Patterns {
                  void compile(String s) {
                      Pattern.compile("café", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                      s.matches("(?iu)straße");
                      s.matches("(?ius:über)");
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesAsciiAndUnicodeAwareRegexes() {
        rewriteRun(
          spec -> spec.recipe(new CaseInsensitiveRegexShouldUseUnicodeCase()),
          java(
            """
              import java.util.regex.Pattern;

              class Patterns {
                  void compile(String s) {
                      Pattern.compile("cafe", Pattern.CASE_INSENSITIVE);
                      Pattern.compile("café", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                      Pattern.compile("café", Pattern.UNICODE_CHARACTER_CLASS | Pattern.CASE_INSENSITIVE);
                      Pattern.compile("café");
                      Pattern.compile("café", Pattern.MULTILINE);
                      s.matches("(?iu)straße");
                      s.matches("(?-i)straße");
                      s.matches("straße");
                  }
              }
              """
          )
        );
    }
}
