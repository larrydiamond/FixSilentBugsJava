package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RedundantJavaCodeTest implements RewriteTest {

    @DocumentExample
    @Test
    void redundantRecordMembersAreRemoved() {
        rewriteRun(
          spec -> spec.recipe(new RedundantRecordMembersShouldBeRemoved()),
          java(
            """
              record Point(int x, int y) {
                  Point {
                  }

                  @Override
                  public int x() {
                      return x;
                  }

                  public int y() {
                      return this.y;
                  }

                  int sum() {
                      return x + y;
                  }
              }

              record Range(int low, int high) {
                  Range(int low, int high) {
                      this.high = high;
                      this.low = low;
                  }
              }
              """,
            """
              record Point(int x, int y) {

                  int sum() {
                      return x + y;
                  }
              }

              record Range(int low, int high) {
              }
              """
          )
        );
    }

    @Test
    void keepsRecordMembersThatDoMore() {
        rewriteRun(
          spec -> spec.recipe(new RedundantRecordMembersShouldBeRemoved()),
          java(
            """
              import java.util.List;

              record Order(String id, List<String> items) {
                  Order {
                      if (id == null) {
                          throw new IllegalArgumentException();
                      }
                  }

                  public List<String> items() {
                      return List.copyOf(items);
                  }

                  // Explains why the accessor exists
                  public String id() {
                      return id;
                  }

                  Order(String id) {
                      this(id, List.of());
                  }
              }

              record Pair(int a, int b) {
                  Pair(int a, int b) {
                      this.a = b;
                      this.b = a;
                  }

                  @Deprecated
                  public int a() {
                      return a;
                  }

                  int b() {
                      return b;
                  }
              }

              record Named(String name) {
                  Named(String other) {
                      this.name = other;
                  }
              }

              class NotARecord {
                  private int x;

                  public int x() {
                      return x;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void permitsIsOmittedForSubclassesInTheSameFile() {
        rewriteRun(
          spec -> spec.recipe(new PermitsShouldBeOmittedForSubclassesInTheSameFile()),
          java(
            """
              sealed interface Shape permits Circle, Square {
              }

              final class Circle implements Shape {
              }

              final class Square implements Shape {
              }
              """,
            """
              sealed interface Shape {
              }

              final class Circle implements Shape {
              }

              final class Square implements Shape {
              }
              """
          )
        );
    }

    @Test
    void keepsPermitsForSubclassesInOtherFiles() {
        rewriteRun(
          spec -> spec.recipe(new PermitsShouldBeOmittedForSubclassesInTheSameFile()),
          java(
            """
              public sealed interface Vehicle permits Car, Bike {
              }

              final class Bike implements Vehicle {
              }
              """
          ),
          java(
            """
              public final class Car implements Vehicle {
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void zeroSerialVersionUidIsRemovedFromRecords() {
        rewriteRun(
          spec -> spec.recipe(new RecordsShouldNotSetSerialVersionUidToZero()),
          java(
            """
              import java.io.Serializable;

              record Money(long cents) implements Serializable {
                  private static final long serialVersionUID = 0L;
              }

              record Rate(double value) implements Serializable {
                  private static final long serialVersionUID = 42L;
              }

              class Legacy implements Serializable {
                  private static final long serialVersionUID = 0L;
              }
              """,
            """
              import java.io.Serializable;

              record Money(long cents) implements Serializable {
              }

              record Rate(double value) implements Serializable {
                  private static final long serialVersionUID = 42L;
              }

              class Legacy implements Serializable {
                  private static final long serialVersionUID = 0L;
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void trailingBreaksAreRemovedFromArrowCases() {
        rewriteRun(
          spec -> spec.recipe(new ArrowCasesShouldNotEndWithBreak()),
          java(
            """
              class Dispatcher {
                  void handle(int code) {
                      outer:
                      for (int i = 0; i < 3; i++) {
                          switch (code) {
                              case 1 -> {
                                  System.out.println("one");
                                  break;
                              }
                              case 2 -> {
                                  break outer;
                              }
                              case 3 -> System.out.println("three");
                              default -> {
                                  break;
                              }
                          }
                      }
                      switch (code) {
                          case 1:
                              System.out.println("one");
                              break;
                          default:
                              break;
                      }
                  }
              }
              """,
            """
              class Dispatcher {
                  void handle(int code) {
                      outer:
                      for (int i = 0; i < 3; i++) {
                          switch (code) {
                              case 1 -> {
                                  System.out.println("one");
                              }
                              case 2 -> {
                                  break outer;
                              }
                              case 3 -> System.out.println("three");
                              default -> {
                              }
                          }
                      }
                      switch (code) {
                          case 1:
                              System.out.println("one");
                              break;
                          default:
                              break;
                      }
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void floatCastsOfDoubleLiteralsBecomeFloatLiterals() {
        rewriteRun(
          spec -> spec.recipe(new FloatLiteralsShouldNotBeCastFromDouble()),
          java(
            """
              class Scale {
                  float half = (float) 0.5;
                  float tenth = (float) 0.1d;
                  float big = (float) 1e10;
                  double kept = (double) 0.5;
                  float fromInt = (float) 2;
                  float edge = (float) 1.000000059604644775390626;
              }
              """,
            """
              class Scale {
                  float half = 0.5f;
                  float tenth = 0.1f;
                  float big = 1e10f;
                  double kept = (double) 0.5;
                  float fromInt = (float) 2;
                  float edge = (float) 1.000000059604644775390626;
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void arrayInitializersUseTheShorthand() {
        rewriteRun(
          spec -> spec.recipe(new ArrayInitializersShouldUseShorthand()),
          java(
            """
              class Sizes {
                  private static final int[] SIZES = new int[]{1, 2, 3};
                  String[][] grid = new String[][]{{"a"}, {"b"}};

                  void use() {
                      String[] names = new String[] {"a", "b"};
                      Object[] values = new String[]{"x"};
                      int[] sized = new int[3];
                      var inferred = new int[]{1};
                      int[] reassigned;
                      reassigned = new int[]{4};
                  }
              }
              """,
            """
              class Sizes {
                  private static final int[] SIZES = {1, 2, 3};
                  String[][] grid = {{"a"}, {"b"}};

                  void use() {
                      String[] names = {"a", "b"};
                      Object[] values = new String[]{"x"};
                      int[] sized = new int[3];
                      var inferred = new int[]{1};
                      int[] reassigned;
                      reassigned = new int[]{4};
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void unnecessaryQualifiedThisBecomesThis() {
        rewriteRun(
          spec -> spec.recipe(new QualifiedThisShouldNotBeUsedUnnecessarily()),
          java(
            """
              class Outer {
                  int value;

                  int read() {
                      return Outer.this.value;
                  }

                  class Inner {
                      int value;

                      int outer() {
                          return Outer.this.value + Inner.this.value;
                      }
                  }

                  Runnable task() {
                      return new Runnable() {
                          @Override
                          public void run() {
                              System.out.println(Outer.this.value);
                          }
                      };
                  }

                  Runnable lambda() {
                      return () -> System.out.println(Outer.this.value);
                  }
              }
              """,
            """
              class Outer {
                  int value;

                  int read() {
                      return this.value;
                  }

                  class Inner {
                      int value;

                      int outer() {
                          return Outer.this.value + this.value;
                      }
                  }

                  Runnable task() {
                      return new Runnable() {
                          @Override
                          public void run() {
                              System.out.println(Outer.this.value);
                          }
                      };
                  }

                  Runnable lambda() {
                      return () -> System.out.println(this.value);
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void abstractMethodsRepeatingAnInterfaceAreRemoved() {
        rewriteRun(
          spec -> spec.recipe(new RedundantAbstractMethodsShouldBeRemoved()),
          java(
            """
              import java.io.IOException;

              interface Store {
                  String load(String key) throws IOException;

                  void save(String key);

                  Object find(String key);

                  void delete(String key) throws IOException;
              }

              abstract class BaseStore implements Store {
                  @Override
                  public abstract String load(String key) throws IOException;

                  /** Saves without flushing. */
                  public abstract void save(String key);

                  public abstract String find(String key);

                  public abstract void delete(String key);

                  abstract void flush();
              }
              """,
            """
              import java.io.IOException;

              interface Store {
                  String load(String key) throws IOException;

                  void save(String key);

                  Object find(String key);

                  void delete(String key) throws IOException;
              }

              abstract class BaseStore implements Store {

                  /** Saves without flushing. */
                  public abstract void save(String key);

                  public abstract String find(String key);

                  public abstract void delete(String key);

                  abstract void flush();
              }
              """
          )
        );
    }

    @Test
    void keepsAbstractMethodsOfClassesAndAnnotatedOnes() {
        rewriteRun(
          spec -> spec.recipe(new RedundantAbstractMethodsShouldBeRemoved()),
          java(
            """
              interface Named {
                  String name();
              }

              abstract class Base {
                  abstract void run();
              }

              abstract class Child extends Base implements Named {
                  @Override
                  abstract void run();

                  @Deprecated
                  public abstract String name();
              }

              class Concrete implements Named {
                  public String name() {
                      return "x";
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void redundantSupertypesAreRemoved() {
        rewriteRun(
          spec -> spec.recipe(new RedundantSupertypesShouldBeRemoved()),
          java(
            """
              import java.io.Closeable;
              import java.io.Serializable;
              import java.util.ArrayList;
              import java.util.Collection;
              import java.util.List;
              import java.util.RandomAccess;

              class Plain extends Object {
              }

              class Names extends ArrayList<String> implements List<String>, Serializable, Comparable<Names> {
                  public int compareTo(Names other) {
                      return 0;
                  }
              }

              interface Source extends AutoCloseable, Closeable {
              }

              abstract class Items implements RandomAccess, List<String>, Collection<String> {
              }
              """,
            """
              import java.io.Closeable;
              import java.io.Serializable;
              import java.util.ArrayList;
              import java.util.Collection;
              import java.util.List;
              import java.util.RandomAccess;

              class Plain {
              }

              class Names extends ArrayList<String> implements Comparable<Names> {
                  public int compareTo(Names other) {
                      return 0;
                  }
              }

              interface Source extends Closeable {
              }

              abstract class Items implements RandomAccess, List<String> {
              }
              """
          )
        );
    }
}
