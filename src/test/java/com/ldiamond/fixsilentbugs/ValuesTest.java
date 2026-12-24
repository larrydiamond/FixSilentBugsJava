package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ValuesTest implements RewriteTest {

    @DocumentExample
    @Test
    void duplicatesAreRemovedFromSetOfAndMapOf() {
        rewriteRun(
          spec -> spec.recipe(new ImmutableCollectionFactoriesShouldNotHaveDuplicates()),
          java(
            """
              import java.time.DayOfWeek;
              import java.util.Map;
              import java.util.Set;

              class Calendar {
                  static final String MON = "mon";
                  static final Set<String> CODES = Set.of("a", "b", "a", MON, MON);
                  static final Set<DayOfWeek> WEEKEND = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY);
                  static final Map<String, Integer> SIZES = Map.of("s", 1, "m", 2, "s", 1);

                  Set<Integer> local(int n) {
                      return Set.of(n, 1, n);
                  }
              }
              """,
            """
              import java.time.DayOfWeek;
              import java.util.Map;
              import java.util.Set;

              class Calendar {
                  static final String MON = "mon";
                  static final Set<String> CODES = Set.of("a", "b", MON);
                  static final Set<DayOfWeek> WEEKEND = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
                  static final Map<String, Integer> SIZES = Map.of("s", 1, "m", 2);

                  Set<Integer> local(int n) {
                      return Set.of(n, 1);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesDistinctElementsAndAmbiguousKeys() {
        rewriteRun(
          spec -> spec.recipe(new ImmutableCollectionFactoriesShouldNotHaveDuplicates()),
          java(
            """
              import java.util.List;
              import java.util.Map;
              import java.util.Set;

              class Calendar {
                  static final Map<String, Integer> SIZES = Map.of("s", 1, "s", 2);
                  static final List<String> REPEATS = List.of("a", "a");
                  static final Set<Long> MIXED = Set.of(1L, 2L);
                  static final Set<Object> EMPTY = Set.of();

                  Set<String> calls(String[] values) {
                      Set<String> fromArray = Set.of(values);
                      return Set.of(next(), next());
                  }

                  String next() {
                      return "x";
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void toStringReturnsEmptyStringInsteadOfNull() {
        rewriteRun(
          spec -> spec.recipe(new ToStringShouldNotReturnNull()),
          java(
            """
              import java.util.function.Supplier;

              class Name {
                  String value;

                  @Override
                  public String toString() {
                      if (value == null) {
                          return null;
                      }
                      Supplier<String> lazy = () -> {
                          return null;
                      };
                      return value;
                  }

                  String toString(int width) {
                      return null;
                  }

                  String describe() {
                      return null;
                  }
              }
              """,
            """
              import java.util.function.Supplier;

              class Name {
                  String value;

                  @Override
                  public String toString() {
                      if (value == null) {
                          return "";
                      }
                      Supplier<String> lazy = () -> {
                          return null;
                      };
                      return value;
                  }

                  String toString(int width) {
                      return null;
                  }

                  String describe() {
                      return null;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void createdExceptionsAreThrown() {
        rewriteRun(
          spec -> spec.recipe(new CreatedExceptionsShouldBeThrown()),
          java(
            """
              class Account {
                  void withdraw(int amount, boolean closed) {
                      if (amount < 0) {
                          new IllegalArgumentException("negative amount");
                      }
                      if (closed)
                          new IllegalStateException("closed");
                      else
                          new AssertionError("open");
                  }
              }
              """,
            """
              class Account {
                  void withdraw(int amount, boolean closed) {
                      if (amount < 0) {
                          throw new IllegalArgumentException("negative amount");
                      }
                      if (closed)
                          throw new IllegalStateException("closed");
                      else
                          throw new AssertionError("open");
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesCheckedExceptionsAndStatementsFollowedByOthers() {
        rewriteRun(
          spec -> spec.recipe(new CreatedExceptionsShouldBeThrown()),
          java(
            """
              import java.io.IOException;

              class Account {
                  void withdraw(int amount) {
                      if (amount < 0) {
                          new IOException("checked");
                      }
                      if (amount > 100) {
                          new IllegalArgumentException("too much");
                          amount = 100;
                      }
                      RuntimeException kept = new RuntimeException("kept");
                      new Object();
                      new RuntimeException("anonymous") {
                      };
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void scaledRandomDoublesBecomeNextInt() {
        rewriteRun(
          spec -> spec.recipe(new RandomIntegersShouldUseNextInt()),
          java(
            """
              import java.security.SecureRandom;
              import java.util.Random;
              import java.util.concurrent.ThreadLocalRandom;

              class Dice {
                  int roll(Random random, SecureRandom secure) {
                      int a = (int) (random.nextDouble() * 6);
                      int b = (int) (10 * secure.nextFloat());
                      int c = (int) (ThreadLocalRandom.current().nextDouble() * 100);
                      return a + b + c;
                  }
              }
              """,
            """
              import java.security.SecureRandom;
              import java.util.Random;
              import java.util.concurrent.ThreadLocalRandom;

              class Dice {
                  int roll(Random random, SecureRandom secure) {
                      int a = random.nextInt(6);
                      int b = secure.nextInt(10);
                      int c = ThreadLocalRandom.current().nextInt(100);
                      return a + b + c;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesBoundsThatCouldBeZeroAndOtherCasts() {
        rewriteRun(
          spec -> spec.recipe(new RandomIntegersShouldUseNextInt()),
          java(
            """
              import java.util.List;
              import java.util.Random;

              class Dice {
                  void roll(Random random, List<String> items, int n) {
                      int a = (int) (random.nextDouble() * items.size());
                      int b = (int) (random.nextDouble() * n);
                      int c = (int) (random.nextDouble() * 0);
                      long d = (long) (random.nextDouble() * 6);
                      int e = (int) (Math.random() * 6);
                      int f = (int) (random.nextDouble() + 6);
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void hardCodedPiAndEBecomeMathConstants() {
        rewriteRun(
          spec -> spec.recipe(new HardCodedMathConstantsShouldUseMathFields()),
          java(
            """
              class Circle {
                  static final double TAU = 2 * 3.14159;
                  double area(double r) {
                      return 3.14 * r * r;
                  }
                  double growth(double t) {
                      return Math.pow(2.71828, t) + Math.pow(2.718281828459045d, -t);
                  }
              }
              """,
            """
              class Circle {
                  static final double TAU = 2 * Math.PI;
                  double area(double r) {
                      return Math.PI * r * r;
                  }
                  double growth(double t) {
                      return Math.pow(Math.E, t) + Math.pow(Math.E, -t);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesOtherNumbers() {
        rewriteRun(
          spec -> spec.recipe(new HardCodedMathConstantsShouldUseMathFields()),
          java(
            """
              class Circle {
                  float f = 3.14f;
                  double rounded = 3.1416;
                  double tooShort = 3.1;
                  double e = 2.71;
                  double other = 3.15;
                  double exponent = 314e-2;
              }
              """
          )
        );
    }
}
