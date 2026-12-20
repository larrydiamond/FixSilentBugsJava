package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class JUnit5TestsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion().classpath("junit-jupiter-api"));
    }

    @DocumentExample
    @Test
    void removesStaticFromTests() {
        rewriteRun(
          spec -> spec.recipe(new JUnit5TestsCantBeStatic()),
          java(
            """
              import org.junit.jupiter.api.Test;
              import org.junit.jupiter.api.RepeatedTest;

              class FooTest {
                  @Test
                  public static void annotatedPublicStatic() {
                  }

                  @Test
                  static void annotatedStatic() {
                  }

                  @RepeatedTest(2) static void sameLine() {
                  }

                  static void helper() {
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Test;
              import org.junit.jupiter.api.RepeatedTest;

              class FooTest {
                  @Test
                  public void annotatedPublicStatic() {
                  }

                  @Test
                  void annotatedStatic() {
                  }

                  @RepeatedTest(2) void sameLine() {
                  }

                  static void helper() {
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void removesPrivateFromTests() {
        rewriteRun(
          spec -> spec.recipe(new JUnit5TestsCantBePrivate()),
          java(
            """
              import org.junit.jupiter.api.Test;
              import org.junit.jupiter.api.TestFactory;
              import java.util.List;

              class FooTest {
                  @Test
                  private void privateTest() {
                  }

                  @TestFactory
                  private List<String> privateFactory() {
                      return List.of();
                  }

                  private void helper() {
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Test;
              import org.junit.jupiter.api.TestFactory;
              import java.util.List;

              class FooTest {
                  @Test
                  void privateTest() {
                  }

                  @TestFactory
                  List<String> privateFactory() {
                      return List.of();
                  }

                  private void helper() {
                  }
              }
              """
          )
        );
    }

    @Test
    void fixesPrivateStaticTestsWithTheCompositeRecipe() {
        rewriteRun(
          spec -> spec.recipeFromResources("com.ldiamond.fixsilentbugs.FixSilentJUnit5Bugs"),
          java(
            """
              import org.junit.jupiter.api.Test;

              class FooTest {
                  @Test
                  private static void neverRuns() {
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Test;

              class FooTest {
                  @Test
                  void neverRuns() {
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesCorrectTestsAlone() {
        rewriteRun(
          spec -> spec.recipeFromResources("com.ldiamond.fixsilentbugs.FixSilentJUnit5Bugs"),
          java(
            """
              import org.junit.jupiter.api.Test;

              class FooTest {
                  @Test
                  void runs() {
                  }

                  private static void helper() {
                  }
              }
              """
          )
        );
    }
}
