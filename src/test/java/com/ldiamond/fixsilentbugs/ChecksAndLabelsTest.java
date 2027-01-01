package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class ChecksAndLabelsTest implements RewriteTest {

    @DocumentExample
    @Test
    void redundantRangeChecksAreRemoved() {
        rewriteRun(
          spec -> spec.recipe(new RedundantRangeChecksShouldBeRemoved()),
          java(
            """
              class Ranges {
                  private int size;
                  private double ratio;

                  boolean checks(int x, long big, float f) {
                      boolean a = x >= 0 && x >= 5 && x <= 100;
                      boolean b = x >= 5 && x <= 100 && x < 200;
                      boolean c = 0 < x && x > 10;
                      boolean d = x > 10 && x >= 10;
                      boolean e = x > -5 && x > -1;
                      boolean f1 = this.size < 10 && this.size <= 100;
                      boolean g = ratio > 0.5 && ratio >= 0.25;
                      boolean h = big >= 0 && big > 1L;
                      boolean i = x >= 5 && x >= 5;
                      boolean j = f > 0.5f && f > 0;
                      boolean k = x >= 0 && x <= 50 && x >= 5 && x <= 100;
                      return a && b && c && d && e && f1 && g && h && i && j && k;
                  }
              }
              """,
            """
              class Ranges {
                  private int size;
                  private double ratio;

                  boolean checks(int x, long big, float f) {
                      boolean a = x >= 5 && x <= 100;
                      boolean b = x >= 5 && x <= 100;
                      boolean c = x > 10;
                      boolean d = x > 10;
                      boolean e = x > -1;
                      boolean f1 = this.size < 10;
                      boolean g = ratio > 0.5;
                      boolean h = big > 1L;
                      boolean i = x >= 5;
                      boolean j = f > 0.5f;
                      boolean k = x <= 50 && x >= 5;
                      return a && b && c && d && e && f1 && g && h && i && j && k;
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsChecksThatMatterOrGuardOtherCode() {
        rewriteRun(
          spec -> spec.recipe(new RedundantRangeChecksShouldBeRemoved()),
          java(
            """
              class Ranges {
                  boolean checks(int x, int y, int[] values, Integer boxed, char c, double d, float f, long big, Ranges other) {
                      boolean a = x >= 0 && values[x] > 3 && x >= 5;
                      boolean b = x >= 0 || x >= 5;
                      boolean c1 = x >= 0 && y >= 5;
                      boolean d1 = x >= 5 && x <= 100;
                      boolean e = boxed >= 0 && boxed >= 5;
                      boolean f1 = c >= 'a' && c >= 'b';
                      boolean g = x >= y && x >= 5;
                      boolean h = x > 5 && x >= 6;
                      boolean i = d > 0.5f && d > 0.25;
                      boolean j = f > 0.5 && f > 0.25f;
                      boolean k = f > 20000000 && f > 0;
                      boolean l = d > 10000000000L && d > 0;
                      boolean m = other.x() > 5 && other.x() > 0;
                      boolean n = x >= 0.5 && x >= 5;
                      boolean o = (x >= 0 && x >= 5) == (y > 0);
                      return a && b && c1 && d1 && e && f1 && g && h && i && j && k && l && m && n && o;
                  }

                  int x() {
                      return 1;
                  }
              }
              """,
            """
              class Ranges {
                  boolean checks(int x, int y, int[] values, Integer boxed, char c, double d, float f, long big, Ranges other) {
                      boolean a = x >= 0 && values[x] > 3 && x >= 5;
                      boolean b = x >= 0 || x >= 5;
                      boolean c1 = x >= 0 && y >= 5;
                      boolean d1 = x >= 5 && x <= 100;
                      boolean e = boxed >= 0 && boxed >= 5;
                      boolean f1 = c >= 'a' && c >= 'b';
                      boolean g = x >= y && x >= 5;
                      boolean h = x >= 6;
                      boolean i = d > 0.5f;
                      boolean j = f > 0.5 && f > 0.25f;
                      boolean k = f > 20000000 && f > 0;
                      boolean l = d > 10000000000L && d > 0;
                      boolean m = other.x() > 5 && other.x() > 0;
                      boolean n = x >= 0.5 && x >= 5;
                      boolean o = (x >= 5) == (y > 0);
                      return a && b && c1 && d1 && e && f1 && g && h && i && j && k && l && m && n && o;
                  }

                  int x() {
                      return 1;
                  }
              }
              """
          )
        );
    }

    @Test
    void removesLaterChecksPastOtherCode() {
        rewriteRun(
          spec -> spec.recipe(new RedundantRangeChecksShouldBeRemoved()),
          java(
            """
              class Ranges {
                  boolean check(int x, int[] values) {
                      return x >= 5 && values[x] > 3 && x >= 0;
                  }
              }
              """,
            """
              class Ranges {
                  boolean check(int x, int[] values) {
                      return x >= 5 && values[x] > 3;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void switchCasesListTheirLabelsTogether() {
        rewriteRun(
          spec -> spec.recipe(new SwitchCasesShouldUseCommaSeparatedLabels()),
          java(
            """
              class Modes {
                  enum Color { RED, GREEN, BLUE }

                  static final int ONE = 1;

                  int statement(String mode, Color color, int n) {
                      switch (mode) {
                          case "a":
                          case "b":
                          case "c":
                              System.out.println("abc");
                              break;
                          case "d":
                              System.out.println("d");
                              break;
                          default:
                              System.out.println("other");
                      }
                      switch (color) {
                          case RED:
                          case GREEN:
                              return 1;
                          default:
                              return 2;
                      }
                  }

                  int expression(int n) {
                      return switch (n) {
                          case Modes.ONE:
                          case 2:
                              yield 1;
                          default:
                              yield 3;
                      };
                  }
              }
              """,
            """
              class Modes {
                  enum Color { RED, GREEN, BLUE }

                  static final int ONE = 1;

                  int statement(String mode, Color color, int n) {
                      switch (mode) {
                          case "a", "b", "c":
                              System.out.println("abc");
                              break;
                          case "d":
                              System.out.println("d");
                              break;
                          default:
                              System.out.println("other");
                      }
                      switch (color) {
                          case RED, GREEN:
                              return 1;
                          default:
                              return 2;
                      }
                  }

                  int expression(int n) {
                      return switch (n) {
                          case Modes.ONE, 2:
                              yield 1;
                          default:
                              yield 3;
                      };
                  }
              }
              """,
            spec -> spec.markers(javaVersion(17))
          )
        );
    }

    @Test
    void leavesDefaultCommentsArrowsAndOlderJava() {
        rewriteRun(
          spec -> spec.recipe(new SwitchCasesShouldUseCommaSeparatedLabels()),
          java(
            """
              class Modes {
                  void statement(String mode, int n) {
                      switch (mode) {
                          case "a":
                          default:
                              System.out.println("a or other");
                      }
                      switch (mode) {
                          case "a":
                          // b shares the handling of a
                          case "b":
                              System.out.println("ab");
                              break;
                          case "c":
                              System.out.println("c");
                          case "d":
                              System.out.println("cd");
                              break;
                          case "e":
                      }
                      switch (n) {
                          case 1 -> System.out.println("one");
                          case 2 -> System.out.println("two");
                          default -> System.out.println("many");
                      }
                  }
              }
              """,
            spec -> spec.markers(javaVersion(17))
          ),
          java(
            """
              class OldModes {
                  void statement(String mode) {
                      switch (mode) {
                          case "a":
                          case "b":
                              System.out.println("ab");
                              break;
                          default:
                      }
                  }
              }
              """,
            spec -> spec.markers(javaVersion(11))
          )
        );
    }

    @DocumentExample
    @Test
    void controlCharactersInLiteralsAreEscaped() {
        rewriteRun(
          spec -> spec.recipe(new ControlCharactersInLiteralsShouldBeEscaped()),
          java(
            "class Texts {\n" +
            "    String tab = \"A\tB\";\n" +
            "    String zeroWidth = \"foo\u200Bbar\";\n" +
            "    String noBreak = \"100\u00A0km\";\n" +
            "    String formFeed = \"page\fbreak\";\n" +
            "    String backspace = \"x\by\";\n" +
            "    String escapedBackslash = \"\\\\\tz\";\n" +
            "    char tabChar = '\t';\n" +
            "    char bell = '\u0007';\n" +
            "}\n",
            "class Texts {\n" +
            "    String tab = \"A\\tB\";\n" +
            "    String zeroWidth = \"foo\\u200Bbar\";\n" +
            "    String noBreak = \"100\\u00A0km\";\n" +
            "    String formFeed = \"page\\fbreak\";\n" +
            "    String backspace = \"x\\by\";\n" +
            "    String escapedBackslash = \"\\\\\\tz\";\n" +
            "    char tabChar = '\\t';\n" +
            "    char bell = '\\u0007';\n" +
            "}\n"
          )
        );
    }

    @Test
    void leavesVisibleCharactersAndTextBlocks() {
        rewriteRun(
          spec -> spec.recipe(new ControlCharactersInLiteralsShouldBeEscaped()),
          java(
            "class Texts {\n" +
            "    String plain = \"hello world\";\n" +
            "    String escaped = \"A\\tB\";\n" +
            "    String accented = \"caf\u00E9\";\n" +
            "    String block = \"\"\"\n" +
            "        a\tb\n" +
            "        \"\"\";\n" +
            "    int number = 42;\n" +
            "    Object nothing = null;\n" +
            "}\n"
          )
        );
    }

    @DocumentExample
    @Test
    void equalsParametersAreNotAnnotatedNonNull() {
        rewriteRun(
          spec -> spec.recipe(new EqualsParametersShouldNotBeNonnull()),
          java(
            """
              import javax.annotation.Nonnull;

              class Point {
                  @Override
                  public boolean equals(@Nonnull Object obj) {
                      return obj instanceof Point;
                  }

                  @Override
                  public int hashCode() {
                      return 1;
                  }
              }
              """,
            """
              class Point {
                  @Override
                  public boolean equals(Object obj) {
                      return obj instanceof Point;
                  }

                  @Override
                  public int hashCode() {
                      return 1;
                  }
              }
              """
          ),
          java(
            """
              import org.jspecify.annotations.NonNull;

              class Line {
                  @Override
                  public boolean equals(final @NonNull Object other) {
                      return other instanceof Line;
                  }

                  void keep(@NonNull Object other) {
                  }
              }
              """,
            """
              import org.jspecify.annotations.NonNull;

              class Line {
                  @Override
                  public boolean equals(final Object other) {
                      return other instanceof Line;
                  }

                  void keep(@NonNull Object other) {
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesOtherParametersAndRunTimeChecks() {
        rewriteRun(
          spec -> spec.recipe(new EqualsParametersShouldNotBeNonnull()),
          java(
            """
              import jakarta.validation.constraints.NotNull;
              import javax.annotation.Nonnull;

              class Point {
                  public boolean equals(@NotNull Object obj) {
                      return obj instanceof Point;
                  }

                  public boolean equals(@Nonnull Point other) {
                      return other != null;
                  }

                  boolean same(@Nonnull Object obj) {
                      return obj == this;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void controllersWithResponseBodyOnTheClassBecomeRestControllers() {
        rewriteRun(
          spec -> spec.recipe(new ControllersWithResponseBodyShouldBeRestControllers()),
          java(
            """
              import org.springframework.stereotype.Controller;
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.ResponseBody;

              @Controller("greetings")
              @ResponseBody
              public class MyController {
                  @GetMapping("/hello")
                  public String hello() {
                      return "Hello World!";
                  }
              }
              """,
            """
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.RestController;

              @RestController("greetings")
              public class MyController {
                  @GetMapping("/hello")
                  public String hello() {
                      return "Hello World!";
                  }
              }
              """
          )
        );
    }

    @Test
    void controllersWithResponseBodyOnEveryHandlerBecomeRestControllers() {
        rewriteRun(
          spec -> spec.recipe(new ControllersWithResponseBodyShouldBeRestControllers()),
          java(
            """
              import org.springframework.stereotype.Controller;
              import org.springframework.web.bind.annotation.ExceptionHandler;
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.PostMapping;
              import org.springframework.web.bind.annotation.ResponseBody;

              @Controller
              public class MyController {
                  @ResponseBody
                  @GetMapping("/hello")
                  public String hello() {
                      return "Hello World!";
                  }

                  @PostMapping("/foo")
                  @ResponseBody
                  public String foo() {
                      return "Foo";
                  }

                  @ResponseBody
                  @ExceptionHandler(IllegalStateException.class)
                  public String failed() {
                      return "Failed";
                  }

                  private String helper() {
                      return "helper";
                  }
              }
              """,
            """
              import org.springframework.web.bind.annotation.ExceptionHandler;
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.PostMapping;
              import org.springframework.web.bind.annotation.RestController;

              @RestController
              public class MyController {
                  @GetMapping("/hello")
                  public String hello() {
                      return "Hello World!";
                  }

                  @PostMapping("/foo")
                  public String foo() {
                      return "Foo";
                  }

                  @ExceptionHandler(IllegalStateException.class)
                  public String failed() {
                      return "Failed";
                  }

                  private String helper() {
                      return "helper";
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesControllersThatRenderViews() {
        rewriteRun(
          spec -> spec.recipe(new ControllersWithResponseBodyShouldBeRestControllers()),
          java(
            """
              import org.springframework.stereotype.Controller;
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.RequestMapping;
              import org.springframework.web.bind.annotation.ResponseBody;
              import org.springframework.web.bind.annotation.RestController;

              @Controller
              class Pages {
                  @ResponseBody
                  @GetMapping("/data")
                  public String data() {
                      return "data";
                  }

                  @RequestMapping("/page")
                  public String page() {
                      return "page";
                  }
              }

              @Controller
              class NoHandlers {
                  @ResponseBody
                  public String notAHandler() {
                      return "x";
                  }
              }

              @RestController
              @ResponseBody
              class AlreadyRest {
              }

              @ResponseBody
              class NotAController {
              }
              """
          )
        );
    }
}
