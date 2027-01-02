package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ArithmeticTest implements RewriteTest {

    @DocumentExample
    @Test
    void remaindersOfHashCodesAndRandomNumbersUseFloorMod() {
        rewriteRun(
          spec -> spec.recipe(new RemaindersOfHashCodesAndRandomNumbersShouldUseFloorMod()),
          java(
            """
              import java.util.Arrays;
              import java.util.Objects;
              import java.util.Random;

              class Buckets {
                  int index(Object key, int buckets) {
                      return Math.abs(key.hashCode()) % buckets;
                  }

                  int indexOf(Object a, Object b, String[] names, Random random) {
                      int i = Math.abs(Objects.hash(a, b)) % 16;
                      int j = Math.abs(Objects.hashCode(a)) % 16;
                      int k = (Math.abs(Arrays.hashCode(names))) % 16;
                      int l = Math.abs(System.identityHashCode(a)) % 16;
                      int m = Math.abs(random.nextInt()) % 16;
                      long n = Math.abs(random.nextLong()) % 16L;
                      return i + j + k + l + m + (int) n;
                  }
              }
              """,
            """
              import java.util.Arrays;
              import java.util.Objects;
              import java.util.Random;

              class Buckets {
                  int index(Object key, int buckets) {
                      return Math.floorMod(key.hashCode(), buckets);
                  }

                  int indexOf(Object a, Object b, String[] names, Random random) {
                      int i = Math.floorMod(Objects.hash(a, b), 16);
                      int j = Math.floorMod(Objects.hashCode(a), 16);
                      int k = Math.floorMod(Arrays.hashCode(names), 16);
                      int l = Math.floorMod(System.identityHashCode(a), 16);
                      int m = Math.floorMod(random.nextInt(), 16);
                      long n = Math.floorMod(random.nextLong(), 16L);
                      return i + j + k + l + m + (int) n;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesBoundedValuesAndDivisorsThatAreNotPositive() {
        rewriteRun(
          spec -> spec.recipe(new RemaindersOfHashCodesAndRandomNumbersShouldUseFloorMod()),
          java(
            """
              import java.util.Random;

              class Buckets {
                  int index(Object key, int value, Random random) {
                      int a = Math.abs(value) % 16;
                      int b = Math.abs(random.nextInt(100)) % 16;
                      int c = Math.abs(key.hashCode()) % -16;
                      int d = Math.abs(key.hashCode()) % 0;
                      int e = Math.abs(key.hashCode()) / 16;
                      int f = Math.max(key.hashCode(), 0) % 16;
                      int g = Math.abs(key.hashCode()) % -value;
                      return a + b + c + d + e + f + g;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void oddnessChecksWorkForNegativeNumbers() {
        rewriteRun(
          spec -> spec.recipe(new OddnessChecksShouldWorkForNegativeNumbers()),
          java(
            """
              class Parity {
                  boolean isOdd(int x) {
                      return x % 2 == 1;
                  }

                  boolean isEven(long x) {
                      return x % 2 != 1L;
                  }

                  boolean reversed(int x) {
                      return 1 == (x % 2);
                  }

                  boolean reversedEven(int x) {
                      return 1 != x % 2;
                  }
              }
              """,
            """
              class Parity {
                  boolean isOdd(int x) {
                      return x % 2 != 0;
                  }

                  boolean isEven(long x) {
                      return x % 2 == 0L;
                  }

                  boolean reversed(int x) {
                      return 0 != (x % 2);
                  }

                  boolean reversedEven(int x) {
                      return 0 == x % 2;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesOtherRemainderChecks() {
        rewriteRun(
          spec -> spec.recipe(new OddnessChecksShouldWorkForNegativeNumbers()),
          java(
            """
              class Parity {
                  boolean checks(int x, char c, int one) {
                      boolean a = x % 2 == 0;
                      boolean b = x % 3 == 1;
                      boolean c2 = c % 2 == 1;
                      boolean d = x % 2 > 1;
                      boolean e = x % 2 == one;
                      boolean f = x / 2 == 1;
                      boolean g = x % 2 == -1;
                      boolean h = 2 == x % 2;
                      boolean i = x % 2 == 1.0;
                      return a || b || c2 || d || e || f || g || h || i;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void nanIsCheckedWithIsNaN() {
        rewriteRun(
          spec -> spec.recipe(new NaNShouldBeCheckedWithIsNaN()),
          java(
            """
              class Results {
                  boolean checks(double d, float f, Double boxed, Float boxedFloat) {
                      boolean a = d == Double.NaN;
                      boolean b = Double.NaN != d;
                      boolean c = f == Float.NaN;
                      boolean e = boxed != (Double.NaN);
                      boolean g = boxedFloat == Float.NaN;
                      boolean h = f == Double.NaN;
                      return a || b || c || e || g || h;
                  }
              }
              """,
            """
              class Results {
                  boolean checks(double d, float f, Double boxed, Float boxedFloat) {
                      boolean a = Double.isNaN(d);
                      boolean b = !Double.isNaN(d);
                      boolean c = Float.isNaN(f);
                      boolean e = !Double.isNaN(boxed);
                      boolean g = Float.isNaN(boxedFloat);
                      boolean h = Float.isNaN(f);
                      return a || b || c || e || g || h;
                  }
              }
              """
          )
        );
    }

    @Test
    void nanNamedWithoutItsClassIsCheckedToo() {
        rewriteRun(
          spec -> spec.recipe(new NaNShouldBeCheckedWithIsNaN()),
          java(
            """
              import static java.lang.Double.NaN;

              class Results {
                  boolean check(double d) {
                      return d == NaN;
                  }
              }
              """,
            """
              import static java.lang.Double.NaN;

              class Results {
                  boolean check(double d) {
                      return Double.isNaN(d);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesOtherComparisons() {
        rewriteRun(
          spec -> spec.recipe(new NaNShouldBeCheckedWithIsNaN()),
          java(
            """
              class Results {
                  static final double NaN = 0;

                  boolean checks(double d) {
                      boolean a = Double.NaN == Double.NaN;
                      boolean b = d < Double.NaN;
                      boolean c = d == Double.MAX_VALUE;
                      boolean e = d == NaN;
                      boolean f = d == Math.PI;
                      return a || b || c || e || f;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void arithmeticIsWidenedBeforeItIsDone() {
        rewriteRun(
          spec -> spec.recipe(new ArithmeticShouldBeWidenedBeforeItIsDone()),
          java(
            """
              import java.util.Date;

              class Durations {
                  float twoThirds = 2 / 3;
                  long millisInYear = 1_000 * 3_600 * 24 * 365;
                  long bigNum = Integer.MAX_VALUE + 2;
                  long bigNegNum = Integer.MIN_VALUE - 1;
                  double average;

                  Date date(int seconds) {
                      return new Date(seconds * 1_000);
                  }

                  long compute(int factor) {
                      return factor * 10_000;
                  }

                  float compute2(long factor) {
                      return factor / 123;
                  }

                  void assign(int sum, int count) {
                      average = (sum / count);
                  }

                  double ratio(int a, int b, int c) {
                      return a * b / c;
                  }

                  void pass(int a, int b) {
                      Thread.sleep(0x10 * a);
                      takesDouble(a - b);
                  }

                  void takesDouble(double d) {
                  }
              }
              """,
            """
              import java.util.Date;

              class Durations {
                  float twoThirds = 2F / 3;
                  long millisInYear = 1_000L * 3_600 * 24 * 365;
                  long bigNum = (long) Integer.MAX_VALUE + 2;
                  long bigNegNum = (long) Integer.MIN_VALUE - 1;
                  double average;

                  Date date(int seconds) {
                      return new Date((long) seconds * 1_000);
                  }

                  long compute(int factor) {
                      return (long) factor * 10_000;
                  }

                  float compute2(long factor) {
                      return (float) factor / 123;
                  }

                  void assign(int sum, int count) {
                      average = ((double) sum / count);
                  }

                  double ratio(int a, int b, int c) {
                      return (double) a * b / c;
                  }

                  void pass(int a, int b) {
                      Thread.sleep((long) 0x10 * a);
                      takesDouble((double) a - b);
                  }

                  void takesDouble(double d) {
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesArithmeticThatIsAlreadyWideOrCannotLoseAnything() {
        rewriteRun(
          spec -> spec.recipe(new ArithmeticShouldBeWidenedBeforeItIsDone()),
          java(
            """
              import java.util.function.LongSupplier;

              class Durations {
                  long minute = 60 * 1000;
                  long already = 1000L * 3600 * 24 * 365;
                  int narrow = 1000 * 3600;
                  long shift = 1 << 40;
                  long remainder = 7 % 3;
                  long divided = 7 / 2;
                  double mixed = 1.5 * 2;
                  long nested = 2 * (3 * 4);
                  long grouped = 1 + 2 * 3;
                  Long boxed = 1L;
                  long negative = -1;

                  long compute(int a, int b) {
                      long sum = a;
                      sum += a * b;
                      LongSupplier supplier = () -> {
                          return a * b;
                      };
                      String text = "" + a * b;
                      var inferred = a * b;
                      return sum + supplier.getAsLong() + text.length() + inferred;
                  }

                  void varargs(int a, int b) {
                      String.format("%d", a * b);
                  }
              }
              """
          )
        );
    }
}
