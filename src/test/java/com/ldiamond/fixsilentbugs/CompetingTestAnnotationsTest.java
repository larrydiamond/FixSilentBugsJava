package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class CompetingTestAnnotationsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new TestMethodsShouldNotHaveCompetingAnnotations())
          .parser(JavaParser.fromJavaVersion().classpath("junit-jupiter-api", "junit-jupiter-params"));
    }

    @DocumentExample
    @Test
    void testIsRemovedNextToOtherTestAnnotations() {
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.RepeatedTest;
              import org.junit.jupiter.api.Test;
              import org.junit.jupiter.params.ParameterizedTest;
              import org.junit.jupiter.params.provider.ValueSource;

              class PriceTest {
                  @Test
                  @ParameterizedTest
                  @ValueSource(ints = {1, 2})
                  void positive(int price) {
                  }

                  @RepeatedTest(3)
                  @Test
                  void stable() {
                  }

                  @Test
                  void plain() {
                  }
              }
              """,
            """
              import org.junit.jupiter.api.RepeatedTest;
              import org.junit.jupiter.api.Test;
              import org.junit.jupiter.params.ParameterizedTest;
              import org.junit.jupiter.params.provider.ValueSource;

              class PriceTest {
                  @ParameterizedTest
                  @ValueSource(ints = {1, 2})
                  void positive(int price) {
                  }

                  @RepeatedTest(3)
                  void stable() {
                  }

                  @Test
                  void plain() {
                  }
              }
              """
          )
        );
    }

    @Test
    void unusedTestImportIsRemoved() {
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.Test;
              import org.junit.jupiter.api.TestFactory;
              import java.util.List;

              class DynamicTests {
                  @Test
                  @TestFactory
                  List<Object> tests() {
                      return List.of();
                  }
              }
              """,
            """
              import org.junit.jupiter.api.TestFactory;
              import java.util.List;

              class DynamicTests {
                  @TestFactory
                  List<Object> tests() {
                      return List.of();
                  }
              }
              """
          )
        );
    }
}
