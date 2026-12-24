package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RegexArgumentsTest implements RewriteTest {

    @DocumentExample
    @Test
    void bareDotIsEscaped() {
        rewriteRun(
          spec -> spec.recipe(new BareDotShouldNotBeUsedAsRegex()),
          java(
            """
              class Versions {
                  void parse(String version) {
                      String[] parts = version.split(".");
                      String[] limited = version.split(".", 2);
                      String underscored = version.replaceAll(".", "_");
                      String first = version.replaceFirst(".", "_");
                  }
              }
              """,
            """
              class Versions {
                  void parse(String version) {
                      String[] parts = version.split("\\\\.");
                      String[] limited = version.split("\\\\.", 2);
                      String underscored = version.replaceAll("\\\\.", "_");
                      String first = version.replaceFirst("\\\\.", "_");
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesOtherRegexesAndPlainTextMethods() {
        rewriteRun(
          spec -> spec.recipe(new BareDotShouldNotBeUsedAsRegex()),
          java(
            """
              import java.util.regex.Pattern;

              class Versions {
                  void parse(String version) {
                      String[] escaped = version.split("\\\\.");
                      String[] dots = version.split("..");
                      String replaced = version.replace(".", "_");
                      boolean single = version.matches(".");
                      Pattern any = Pattern.compile(".");
                      String replacement = version.replaceAll("x", ".");
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void pipeAndFileSeparatorAreQuoted() {
        rewriteRun(
          spec -> spec.recipe(new PipeAndFileSeparatorShouldBeQuotedInRegex()),
          java(
            """
              import java.io.File;

              class Paths {
                  void parse(String path, String row) {
                      String[] cells = row.split("|");
                      String[] parts = path.split(File.separator);
                      String unix = path.replaceAll(File.separator, "/");
                  }
              }
              """,
            """
              import java.io.File;
              import java.util.regex.Pattern;

              class Paths {
                  void parse(String path, String row) {
                      String[] cells = row.split("\\\\|");
                      String[] parts = path.split(Pattern.quote(File.separator));
                      String unix = path.replaceAll(Pattern.quote(File.separator), "/");
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesQuotedAndOtherSeparators() {
        rewriteRun(
          spec -> spec.recipe(new PipeAndFileSeparatorShouldBeQuotedInRegex()),
          java(
            """
              import java.io.File;
              import java.util.regex.Pattern;

              class Paths {
                  void parse(String path, String row) {
                      String[] cells = row.split("\\\\|");
                      String[] either = row.split("a|b");
                      String[] parts = path.split(Pattern.quote(File.separator));
                      String[] entries = path.split(File.pathSeparator);
                      String replaced = path.replace(File.separator, "/");
                  }
              }
              """
          )
        );
    }
}
