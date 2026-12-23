package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ComparisonsTest implements RewriteTest {

    @DocumentExample
    @Test
    void compareToResultsAreCheckedForTheirSign() {
        rewriteRun(
          spec -> spec.recipe(new CompareToResultsShouldNotBeCheckedForSpecificValues()),
          java(
            """
              import java.util.Comparator;

              class Versions {
                  boolean check(String a, String b, Comparator<String> order, Integer x, Integer y) {
                      boolean after = a.compareTo(b) == 1;
                      boolean before = a.compareTo(b) == -1;
                      boolean notAfter = a.compareTo(b) != 1;
                      boolean notBefore = order.compare(a, b) != -1;
                      boolean flipped = 1 == x.compareTo(y);
                      return after && before && notAfter && notBefore && flipped;
                  }
              }
              """,
            """
              import java.util.Comparator;

              class Versions {
                  boolean check(String a, String b, Comparator<String> order, Integer x, Integer y) {
                      boolean after = a.compareTo(b) > 0;
                      boolean before = a.compareTo(b) < 0;
                      boolean notAfter = a.compareTo(b) <= 0;
                      boolean notBefore = order.compare(a, b) >= 0;
                      boolean flipped = x.compareTo(y) > 0;
                      return after && before && notAfter && notBefore && flipped;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesOtherComparisons() {
        rewriteRun(
          spec -> spec.recipe(new CompareToResultsShouldNotBeCheckedForSpecificValues()),
          java(
            """
              class Versions {
                  int compareTo(Versions other) {
                      return 0;
                  }

                  boolean check(String a, String b, Versions v, int n) {
                      return a.compareTo(b) == 0 || a.compareTo(b) == 2 || a.compareTo(b) > 1 ||
                             a.length() == 1 || v.compareTo(v) == 1 || n == -1;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void compareToReturnsMinusOneInsteadOfMinValue() {
        rewriteRun(
          spec -> spec.recipe(new CompareToShouldNotReturnIntegerMinValue()),
          java(
            """
              import java.util.Comparator;

              import static java.lang.Integer.MIN_VALUE;

              class Priority implements Comparable<Priority> {
                  int level;

                  @Override
                  public int compareTo(Priority other) {
                      if (other == null) {
                          return Integer.MIN_VALUE;
                      }
                      return Integer.compare(level, other.level);
                  }

                  static class ByLevel implements Comparator<Priority> {
                      @Override
                      public int compare(Priority a, Priority b) {
                          return a.level < b.level ? -1 : MIN_VALUE;
                      }

                      int unrelated(Priority a, Priority b) {
                          return MIN_VALUE;
                      }
                  }
              }
              """,
            """
              import java.util.Comparator;

              import static java.lang.Integer.MIN_VALUE;

              class Priority implements Comparable<Priority> {
                  int level;

                  @Override
                  public int compareTo(Priority other) {
                      if (other == null) {
                          return -1;
                      }
                      return Integer.compare(level, other.level);
                  }

                  static class ByLevel implements Comparator<Priority> {
                      @Override
                      public int compare(Priority a, Priority b) {
                          return a.level < b.level ? -1 : MIN_VALUE;
                      }

                      int unrelated(Priority a, Priority b) {
                          return MIN_VALUE;
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void compareReturningMinValueDirectlyIsFixed() {
        rewriteRun(
          spec -> spec.recipe(new CompareToShouldNotReturnIntegerMinValue()),
          java(
            """
              import java.util.Comparator;

              class NullsFirst implements Comparator<String> {
                  @Override
                  public int compare(String a, String b) {
                      if (a == null) {
                          return Integer.MIN_VALUE;
                      }
                      Comparator<String> inner = (x, y) -> {
                          return Integer.MIN_VALUE;
                      };
                      return inner.compare(a, b);
                  }

                  long compareTo(String other) {
                      return Long.MIN_VALUE;
                  }

                  int compareTo(String a, String b) {
                      return Integer.MIN_VALUE;
                  }

                  int compare(String a) {
                      return Integer.MAX_VALUE;
                  }
              }
              """,
            """
              import java.util.Comparator;

              class NullsFirst implements Comparator<String> {
                  @Override
                  public int compare(String a, String b) {
                      if (a == null) {
                          return -1;
                      }
                      Comparator<String> inner = (x, y) -> {
                          return Integer.MIN_VALUE;
                      };
                      return inner.compare(a, b);
                  }

                  long compareTo(String other) {
                      return Long.MIN_VALUE;
                  }

                  int compareTo(String a, String b) {
                      return Integer.MIN_VALUE;
                  }

                  int compare(String a) {
                      return Integer.MAX_VALUE;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void bigDecimalEqualsBecomesCompareTo() {
        rewriteRun(
          spec -> spec.recipe(new BigDecimalEqualsShouldBeCompareTo()),
          java(
            """
              import java.math.BigDecimal;

              class Invoice {
                  boolean check(BigDecimal total, BigDecimal paid, Object other) {
                      if (total.equals(paid)) {
                          return true;
                      }
                      boolean unpaid = !total.equals(BigDecimal.ZERO);
                      boolean different = total.equals(other) || total.equals(null);
                      return unpaid && different;
                  }
              }
              """,
            """
              import java.math.BigDecimal;

              class Invoice {
                  boolean check(BigDecimal total, BigDecimal paid, Object other) {
                      if (total.compareTo(paid) == 0) {
                          return true;
                      }
                      boolean unpaid = !(total.compareTo(BigDecimal.ZERO) == 0);
                      boolean different = total.equals(other) || total.equals(null);
                      return unpaid && different;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesEqualsOfOtherTypes() {
        rewriteRun(
          spec -> spec.recipe(new BigDecimalEqualsShouldBeCompareTo()),
          java(
            """
              import java.math.BigDecimal;
              import java.math.BigInteger;
              import java.util.Objects;

              class Invoice {
                  boolean check(BigInteger a, BigInteger b, BigDecimal c, BigDecimal d) {
                      return a.equals(b) || Objects.equals(c, d);
                  }
              }
              """
          )
        );
    }
}
