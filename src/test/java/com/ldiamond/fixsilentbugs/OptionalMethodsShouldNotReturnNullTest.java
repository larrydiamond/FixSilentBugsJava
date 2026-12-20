package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class OptionalMethodsShouldNotReturnNullTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new OptionalMethodsShouldNotReturnNull())
          .parser(JavaParser.fromJavaVersion().classpath("jakarta.annotation-api", "jsr305", "jspecify", "spring-core"));
    }

    @DocumentExample
    @Test
    void jakartaNullable() {
        rewriteRun(
          java(
            """
              import jakarta.annotation.Nullable;
              import java.util.Optional;

              class Repo {
                  @Nullable
                  public Optional<String> find(String id) {
                      if (id.isEmpty()) {
                          return null;
                      }
                      return Optional.of(id);
                  }
              }
              """,
            """
              import java.util.Optional;

              class Repo {
                  public Optional<String> find(String id) {
                      if (id.isEmpty()) {
                          return Optional.empty();
                      }
                      return Optional.of(id);
                  }
              }
              """
          )
        );
    }

    @Test
    void javaxAndSpringNullable() {
        rewriteRun(
          java(
            """
              import java.util.Optional;

              class Repo {
                  @javax.annotation.Nullable
                  Optional<String> javax() {
                      return null;
                  }

                  @org.springframework.lang.Nullable
                  Optional<String> spring() {
                      return null;
                  }
              }
              """,
            """
              import java.util.Optional;

              class Repo {
                  Optional<String> javax() {
                      return Optional.empty();
                  }

                  Optional<String> spring() {
                      return Optional.empty();
                  }
              }
              """
          )
        );
    }

    @Test
    void jspecifyTypeUseNullable() {
        rewriteRun(
          java(
            """
              import org.jspecify.annotations.Nullable;
              import java.util.Optional;

              class Repo {
                  public @Nullable Optional<String> afterModifier() {
                      return null;
                  }

                  @Nullable Optional<String> beforeType() {
                      return null;
                  }
              }
              """,
            """
              import java.util.Optional;

              class Repo {
                  public Optional<String> afterModifier() {
                      return Optional.empty();
                  }

                  Optional<String> beforeType() {
                      return Optional.empty();
                  }
              }
              """
          )
        );
    }

    @Test
    void fullyQualifiedOptionalWithoutAnnotation() {
        rewriteRun(
          java(
            """
              class Repo {
                  java.util.Optional<Integer> find() {
                      return null;
                  }
              }
              """,
            """
              import java.util.Optional;

              class Repo {
                  Optional<Integer> find() {
                      return Optional.empty();
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesLambdasNestedClassesAndOtherMethodsAlone() {
        rewriteRun(
          java(
            """
              import jakarta.annotation.Nullable;
              import java.util.Optional;
              import java.util.concurrent.Callable;
              import java.util.function.Supplier;

              class Repo {
                  @Nullable
                  String name() {
                      return null;
                  }

                  Optional<String> find() {
                      Supplier<String> s = () -> null;
                      Callable<String> c = new Callable<String>() {
                          @Override
                          public String call() {
                              return null;
                          }
                      };
                      return Optional.ofNullable(s.get());
                  }
              }
              """
          )
        );
    }

    @Test
    void includedInTheTopLevelRecipe() {
        rewriteRun(
          spec -> spec.recipeFromResources("com.ldiamond.fixsilentbugs.FixSilentBugs"),
          java(
            """
              import java.util.Optional;

              class Repo {
                  Optional<String> find() {
                      return null;
                  }
              }
              """,
            """
              import java.util.Optional;

              class Repo {
                  Optional<String> find() {
                      return Optional.empty();
                  }
              }
              """
          )
        );
    }
}
