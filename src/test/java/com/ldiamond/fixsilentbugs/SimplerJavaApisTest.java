package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class SimplerJavaApisTest implements RewriteTest {

    @DocumentExample
    @Test
    void stringsAreParsedIntoPrimitives() {
        rewriteRun(
          spec -> spec.recipe(new StringsShouldBeParsedIntoPrimitives()),
          java(
            """
              class Parsing {
                  float f;

                  @SuppressWarnings("removal")
                  void parse(String text) {
                      float myFloat = new Float(text);
                      float myFloatValue = (new Float(text)).floatValue();
                      int myInteger = Integer.valueOf(text);
                      int myIntegerValue = Integer.valueOf(text).intValue();
                      long hex = Long.valueOf(text, 16).longValue();
                      boolean flag = Boolean.valueOf(text);
                      f = Float.valueOf(text);
                  }

                  double value(String text) {
                      return Double.valueOf(text);
                  }

                  short small(String text) {
                      return Short.valueOf(text).shortValue();
                  }

                  byte tiny(String text) {
                      return Byte.valueOf(text, 2);
                  }
              }
              """,
            """
              class Parsing {
                  float f;

                  @SuppressWarnings("removal")
                  void parse(String text) {
                      float myFloat = Float.parseFloat(text);
                      float myFloatValue = Float.parseFloat(text);
                      int myInteger = Integer.parseInt(text);
                      int myIntegerValue = Integer.parseInt(text);
                      long hex = Long.parseLong(text, 16);
                      boolean flag = Boolean.parseBoolean(text);
                      f = Float.parseFloat(text);
                  }

                  double value(String text) {
                      return Double.parseDouble(text);
                  }

                  short small(String text) {
                      return Short.parseShort(text);
                  }

                  byte tiny(String text) {
                      return Byte.parseByte(text, 2);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesBoxedValuesThatAreKeptOrConverted() {
        rewriteRun(
          spec -> spec.recipe(new StringsShouldBeParsedIntoPrimitives()),
          java(
            """
              import java.util.function.Supplier;

              class Parsing {
                  Integer boxed;

                  void parse(String text, int number) {
                      Integer kept = Integer.valueOf(text);
                      long widened = Integer.valueOf(text);
                      long converted = Integer.valueOf(text).longValue();
                      int fromNumber = Integer.valueOf(number).intValue();
                      char letter = Character.valueOf('a');
                      boxed = Integer.valueOf(text);
                      Object object = Integer.valueOf(text);
                      int sum = Integer.valueOf(text) + 1;
                      Supplier<Integer> supplier = () -> Integer.valueOf(text);
                  }

                  Integer boxedResult(String text) {
                      return Integer.valueOf(text);
                  }

                  int inLambda(String text) {
                      Supplier<Integer> supplier = () -> {
                          return Integer.valueOf(text);
                      };
                      return supplier.get();
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void valuesAreNotBoxedOnlyToBeUnboxed() {
        rewriteRun(
          spec -> spec.recipe(new ValuesShouldNotBeBoxedOnlyToBeUnboxed()),
          java(
            """
              class Boxing {
                  @SuppressWarnings("removal")
                  void unbox(int primitiveInt, double d, long l, boolean b, char c, int[] values) {
                      int same = Integer.valueOf(primitiveInt).intValue();
                      int dIntValue = Double.valueOf(d).intValue();
                      double widened = Integer.valueOf(primitiveInt).doubleValue();
                      long sum = Long.valueOf(l + 1).longValue() * 2;
                      int narrowed = Long.valueOf(l + 1).intValue();
                      boolean flag = Boolean.valueOf(b).booleanValue();
                      char letter = new Character(c).charValue();
                      int element = Integer.valueOf(values[0]).intValue();
                      int literal = Integer.valueOf(3).intValue();
                  }
              }
              """,
            """
              class Boxing {
                  @SuppressWarnings("removal")
                  void unbox(int primitiveInt, double d, long l, boolean b, char c, int[] values) {
                      int same = primitiveInt;
                      int dIntValue = (int) d;
                      double widened = (double) primitiveInt;
                      long sum = (l + 1) * 2;
                      int narrowed = (int) (l + 1);
                      boolean flag = b;
                      char letter = c;
                      int element = values[0];
                      int literal = 3;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesUnboxingOfOtherValues() {
        rewriteRun(
          spec -> spec.recipe(new ValuesShouldNotBeBoxedOnlyToBeUnboxed()),
          java(
            """
              class Boxing {
                  void unbox(Integer boxed, char c, String text, short s) {
                      int fromBoxed = boxed.intValue();
                      int fromChar = Integer.valueOf(c).intValue();
                      int fromText = Integer.valueOf(text).intValue();
                      int fromShort = Integer.valueOf(s).intValue();
                      int radix = Integer.valueOf(text, 16).intValue();
                      Integer kept = Integer.valueOf(3);
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void objectsAreNotCreatedOnlyToGetTheirClass() {
        rewriteRun(
          spec -> spec.recipe(new ObjectsShouldNotBeCreatedOnlyToGetTheirClass()),
          java(
            """
              import java.util.ArrayList;

              class Classes {
                  static final int SIZE = 10;

                  Class<?> classes() {
                      Class<?> a = new Object().getClass();
                      Class<?> b = new ArrayList<String>().getClass();
                      Class<?> c = (new StringBuilder("x")).getClass();
                      Class<?> d = new ArrayList<>(SIZE).getClass();
                      return new java.util.HashMap<String, String>().getClass();
                  }
              }
              """,
            """
              import java.util.ArrayList;

              class Classes {
                  static final int SIZE = 10;

                  Class<?> classes() {
                      Class<?> a = Object.class;
                      Class<?> b = ArrayList.class;
                      Class<?> c = StringBuilder.class;
                      Class<?> d = ArrayList.class;
                      return java.util.HashMap.class;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesObjectsWhoseCreationDoesMore() {
        rewriteRun(
          spec -> spec.recipe(new ObjectsShouldNotBeCreatedOnlyToGetTheirClass()),
          java(
            """
              import java.util.ArrayList;
              import java.util.List;

              class Classes {
                  class Inner {
                  }

                  Class<?> classes(List<String> names, Classes outer) {
                      Class<?> a = new Object() {
                      }.getClass();
                      Class<?> b = new ArrayList<>(names.subList(0, 1)).getClass();
                      Class<?> c = outer.new Inner().getClass();
                      Class<?> d = names.getClass();
                      String e = new Object().toString();
                      return a;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void threadLocalsUseWithInitial() {
        rewriteRun(
          spec -> spec.recipe(new ThreadLocalsShouldUseWithInitial()),
          java(
            """
              import java.text.DateFormat;
              import java.text.SimpleDateFormat;
              import java.util.ArrayList;
              import java.util.List;

              class Formats {
                  ThreadLocal<List<String>> names =
                      new ThreadLocal<List<String>>() {
                          @Override
                          protected List<String> initialValue() {
                              return new ArrayList<String>();
                          }
                      };
                  ThreadLocal<DateFormat> format;

                  void reset() {
                      format = new ThreadLocal<>() {
                          @Override
                          protected DateFormat initialValue() {
                              return new SimpleDateFormat("yyyy-MM-dd");
                          }
                      };
                  }

                  ThreadLocal<StringBuilder> builder() {
                      return new ThreadLocal<StringBuilder>() {
                          @Override
                          protected StringBuilder initialValue() {
                              return new StringBuilder();
                          }
                      };
                  }
              }
              """,
            """
              import java.text.DateFormat;
              import java.text.SimpleDateFormat;
              import java.util.ArrayList;
              import java.util.List;

              class Formats {
                  ThreadLocal<List<String>> names =
                          ThreadLocal.withInitial(() -> new ArrayList<String>());
                  ThreadLocal<DateFormat> format;

                  void reset() {
                      format = ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd"));
                  }

                  ThreadLocal<StringBuilder> builder() {
                      return ThreadLocal.withInitial(() -> new StringBuilder());
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesThreadLocalSubclassesThatDoMore() {
        rewriteRun(
          spec -> spec.recipe(new ThreadLocalsShouldUseWithInitial()),
          java(
            """
              import java.util.ArrayList;
              import java.util.List;

              class Formats {
                  ThreadLocal<List<String>> withRemove = new ThreadLocal<List<String>>() {
                      @Override
                      protected List<String> initialValue() {
                          return new ArrayList<>();
                      }

                      @Override
                      public void remove() {
                          super.remove();
                      }
                  };
                  ThreadLocal<String> usesThis = new ThreadLocal<String>() {
                      @Override
                      protected String initialValue() {
                          return this.toString();
                      }
                  };
                  ThreadLocal<String> usesOwnMethod = new ThreadLocal<String>() {
                      @Override
                      protected String initialValue() {
                          return String.valueOf(get());
                      }
                  };
                  ThreadLocal<String> twoStatements = new ThreadLocal<String>() {
                      @Override
                      protected String initialValue() {
                          String value = "x";
                          return value;
                      }
                  };
                  ThreadLocal<String> commented = new ThreadLocal<String>() {
                      @Override
                      protected String initialValue() {
                          // the default
                          return "x";
                      }
                  };
                  ThreadLocal<String> notInitialValue = new ThreadLocal<String>() {
                      @Override
                      public String get() {
                          return "x";
                      }
                  };
                  InheritableThreadLocal<String> inheritable = new InheritableThreadLocal<String>() {
                      @Override
                      protected String initialValue() {
                          return "x";
                      }
                  };
                  ThreadLocal<String> plain = new ThreadLocal<>();

                  void local() {
                      var inferred = new ThreadLocal<String>() {
                          @Override
                          protected String initialValue() {
                              return "x";
                          }
                      };
                      Object object = new ThreadLocal<String>() {
                          @Override
                          protected String initialValue() {
                              return "x";
                          }
                      };
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void nullSafeEqualityUsesObjectsEquals() {
        rewriteRun(
          spec -> spec.recipe(new NullSafeEqualityShouldUseObjectsEquals()),
          java(
            """
              class Person {
                  String name;

                  boolean same(String a, String b, Person other) {
                      boolean x = a != null ? a.equals(b) : b == null;
                      boolean y = a == null ? b == null : a.equals(b);
                      boolean z = (null != this.name) ? this.name.equals(other.name) : null == other.name;
                      return x && y && z;
                  }
              }
              """,
            """
              import java.util.Objects;

              class Person {
                  String name;

                  boolean same(String a, String b, Person other) {
                      boolean x = Objects.equals(a, b);
                      boolean y = Objects.equals(a, b);
                      boolean z = Objects.equals(this.name, other.name);
                      return x && y && z;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesChecksThatDifferFromObjectsEquals() {
        rewriteRun(
          spec -> spec.recipe(new NullSafeEqualityShouldUseObjectsEquals()),
          java(
            """
              class Person {
                  String name;

                  String name() {
                      return name;
                  }

                  boolean same(String a, String b, String c, Person other) {
                      boolean wrongNull = a != null ? a.equals(b) : c == null;
                      boolean wrongReceiver = a != null ? b.equals(a) : b == null;
                      boolean notNullCheck = a != null ? a.equals(b) : b != null;
                      boolean swapped = a == null ? a.equals(b) : b == null;
                      boolean call = name() != null ? name().equals(b) : b == null;
                      boolean otherCall = a != null ? a.equals(other.name()) : other.name() == null;
                      boolean notEquals = a != null ? a.equalsIgnoreCase(b) : b == null;
                      boolean comparison = a.length() > 1 ? a.equals(b) : b == null;
                      boolean bothNull = a != null ? a.equals(b) : null == null;
                      return wrongNull && wrongReceiver && notNullCheck && swapped && call && otherCall && notEquals &&
                             comparison && bothNull;
                  }
              }
              """
          )
        );
    }
}
