package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class FieldModifiersTest implements RewriteTest {

    @DocumentExample
    @Test
    void finalFieldsWithConstantValuesBecomeStatic() {
        rewriteRun(
          spec -> spec.recipe(new FinalFieldsWithConstantValuesShouldBeStatic()),
          java(
            """
              class Settings {
                  private final String whatever = "default";
                  final int MAX_RETRIES = 3, MIN_RETRIES = -1;
                  public final long TIMEOUT = (60 * 1000L);
                  private final boolean enabled = !false;

                  void use() {
                      final int local = 5;
                  }
              }
              """,
            """
              class Settings {
                  private static final String whatever = "default";
                  static final int MAX_RETRIES = 3, MIN_RETRIES = -1;
                  public static final long TIMEOUT = (60 * 1000L);
                  private static final boolean enabled = !false;

                  void use() {
                      final int local = 5;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesFinalFieldsThatAreNotConstants() {
        rewriteRun(
          spec -> spec.recipe(new FinalFieldsWithConstantValuesShouldBeStatic()),
          java(
            """
              import java.io.Serializable;
              import java.util.ArrayList;
              import java.util.List;

              class Settings {
                  private final String name;
                  private final List<String> items = new ArrayList<>();
                  private final long created = System.currentTimeMillis();
                  private final String nothing = null;
                  private final int counter = 0, copy = counter;
                  @Deprecated
                  private final int annotated = 1;
                  private static final int ALREADY = 1;
                  private int notFinal = 1;

                  Settings(String name) {
                      this.name = name;
                  }

                  static class Message implements Serializable {
                      private final int version = 1;
                  }

                  interface Defaults {
                      int LIMIT = 1;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void publicStaticFieldsBecomeFinal() {
        rewriteRun(
          spec -> spec.recipe(new PublicStaticFieldsShouldBeFinal()),
          java(
            """
              import java.util.ArrayList;
              import java.util.List;

              public class Config {
                  public static String NAME = "config";
                  public static List<String> ITEMS = new ArrayList<>();
                  public static int COUNT = 0;
                  public static int TOTAL = 0;
                  public static int LIMIT = 0;
                  public static String ASSIGNED_ELSEWHERE = "a";
                  public static String UNINITIALIZED;
                  public static volatile boolean running = true;
                  static String notPublic = "x";

                  static void touch() {
                      COUNT++;
                      TOTAL += 2;
                      ITEMS.add(NAME);
                  }
              }
              """,
            """
              import java.util.ArrayList;
              import java.util.List;

              public class Config {
                  public static final String NAME = "config";
                  public static final List<String> ITEMS = new ArrayList<>();
                  public static int COUNT = 0;
                  public static int TOTAL = 0;
                  public static final int LIMIT = 0;
                  public static String ASSIGNED_ELSEWHERE = "a";
                  public static String UNINITIALIZED;
                  public static volatile boolean running = true;
                  static String notPublic = "x";

                  static void touch() {
                      COUNT++;
                      TOTAL += 2;
                      ITEMS.add(NAME);
                  }
              }
              """
          ),
          java(
            """
              class Other {
                  void change() {
                      Config.ASSIGNED_ELSEWHERE = "b";
                      int negative = -Config.LIMIT;
                  }
              }
              """
          )
        );
    }

    @Test
    void cleanupCompositeRunsTheFieldRecipes() {
        rewriteRun(
          spec -> spec.recipeFromResources("com.ldiamond.fixsilentbugs.CodeCleanups"),
          java(
            """
              public class Limits {
                  public static int MAX = 10;
                  private final int min = 1;
              }
              """,
            """
              public class Limits {
                  public static final int MAX = 10;
                  private static final int min = 1;
              }
              """
          )
        );
    }
}
