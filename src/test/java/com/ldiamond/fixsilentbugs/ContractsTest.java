package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ContractsTest implements RewriteTest {

    @DocumentExample
    @Test
    void comparisonsDoNotSubtract() {
        rewriteRun(
          spec -> spec.recipe(new ComparisonsShouldNotSubtract()),
          java(
            """
              import java.util.Comparator;
              import java.util.List;

              class Event implements Comparable<Event> {
                  int priority;
                  long timestamp;
                  double weight;
                  Integer boxed;

                  @Override
                  public int compareTo(Event other) {
                      if (priority != other.priority) {
                          return this.priority - other.priority;
                      }
                      return (int) (this.timestamp - other.timestamp);
                  }

                  static void sort(List<Event> events) {
                      events.sort((left, right) -> (int) (left.weight - right.weight));
                      events.sort((left, right) -> {
                          return left.boxed - right.boxed;
                      });
                  }

                  static class ByPriority implements Comparator<Event> {
                      @Override
                      public int compare(Event left, Event right) {
                          return (left.priority - right.priority);
                      }
                  }
              }
              """,
            """
              import java.util.Comparator;
              import java.util.List;

              class Event implements Comparable<Event> {
                  int priority;
                  long timestamp;
                  double weight;
                  Integer boxed;

                  @Override
                  public int compareTo(Event other) {
                      if (priority != other.priority) {
                          return Integer.compare(this.priority, other.priority);
                      }
                      return Long.compare(this.timestamp, other.timestamp);
                  }

                  static void sort(List<Event> events) {
                      events.sort((left, right) -> Double.compare(left.weight, right.weight));
                      events.sort((left, right) -> {
                          return Integer.compare(left.boxed, right.boxed);
                      });
                  }

                  static class ByPriority implements Comparator<Event> {
                      @Override
                      public int compare(Event left, Event right) {
                          return Integer.compare(left.priority, right.priority);
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void floatDifferencesUseFloatCompare() {
        rewriteRun(
          spec -> spec.recipe(new ComparisonsShouldNotSubtract()),
          java(
            """
              import java.util.Comparator;

              class Score {
                  float value;

                  static final Comparator<Score> BY_VALUE = (a, b) -> (int) (a.value - b.value);
              }
              """,
            """
              import java.util.Comparator;

              class Score {
                  float value;

                  static final Comparator<Score> BY_VALUE = (a, b) -> Float.compare(a.value, b.value);
              }
              """
          )
        );
    }

    @Test
    void leavesSubtractionsThatCannotOverflowAndOtherMethods() {
        rewriteRun(
          spec -> spec.recipe(new ComparisonsShouldNotSubtract()),
          java(
            """
              import java.util.function.IntBinaryOperator;

              class Version implements Comparable<Version> {
                  short major;
                  char letter;
                  int minor;
                  long build;

                  @Override
                  public int compareTo(Version other) {
                      if (major != other.major) {
                          return major - other.major;
                      }
                      if (letter != other.letter) {
                          return letter - other.letter;
                      }
                      if (minor != other.minor) {
                          return minor + other.minor;
                      }
                      if (build != other.build) {
                          return (int) build;
                      }
                      Runnable nested = new Runnable() {
                          public void run() {
                          }

                          int distance() {
                              return minor - other.minor;
                          }
                      };
                      return 0;
                  }

                  int difference(Version other) {
                      return minor - other.minor;
                  }

                  int compare(Version other) {
                      return minor - other.minor;
                  }

                  IntBinaryOperator minus() {
                      return (a, b) -> a - b;
                  }

                  int mixed(Version other) {
                      IntBinaryOperator op = (a, b) -> {
                          return a - b;
                      };
                      return op.applyAsInt(minor, other.minor);
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void stringsAreComparedWithCharSequencesUsingContentEquals() {
        rewriteRun(
          spec -> spec.recipe(new StringsShouldBeComparedWithCharSequencesUsingContentEquals()),
          java(
            """
              import java.nio.CharBuffer;

              class Checks {
                  boolean isSuccess(String expected, StringBuilder actual) {
                      return expected.equals(actual);
                  }

                  boolean checkPrefix(String text, CharSequence prefix, StringBuffer buffer, CharBuffer chars) {
                      return text.equals(prefix) || "x".equals(buffer) || text.equals(chars);
                  }
              }
              """,
            """
              import java.nio.CharBuffer;

              class Checks {
                  boolean isSuccess(String expected, StringBuilder actual) {
                      return expected.contentEquals(actual);
                  }

                  boolean checkPrefix(String text, CharSequence prefix, StringBuffer buffer, CharBuffer chars) {
                      return text.contentEquals(prefix) || "x".contentEquals(buffer) || text.contentEquals(chars);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesEqualsWithStringsAndOtherObjects() {
        rewriteRun(
          spec -> spec.recipe(new StringsShouldBeComparedWithCharSequencesUsingContentEquals()),
          java(
            """
              class Checks {
                  boolean checks(String text, String other, Object object, StringBuilder builder) {
                      return text.equals(other) || text.equals(object) || text.equals(null) || builder.equals(text) ||
                             text.equalsIgnoreCase(other) || text.equals(builder.toString());
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void inputStreamReadReturnsUnsignedBytes() {
        rewriteRun(
          spec -> spec.recipe(new InputStreamReadShouldReturnUnsignedBytes()),
          java(
            """
              import java.io.InputStream;

              class BufferStream extends InputStream {
                  private final byte[] buffer;
                  private int position;
                  private byte last;

                  BufferStream(byte[] buffer) {
                      this.buffer = buffer;
                  }

                  @Override
                  public int read() {
                      if (position == buffer.length) {
                          return -1;
                      }
                      return buffer[position++];
                  }

                  static class Ternary extends BufferStream {
                      Ternary(byte[] buffer) {
                          super(buffer);
                      }

                      @Override
                      public int read() {
                          byte[] bytes = new byte[1];
                          return bytes.length == 0 ? -1 : (bytes[0]);
                      }
                  }

                  static class Assigning extends BufferStream {
                      private byte last;

                      Assigning(byte[] buffer) {
                          super(buffer);
                      }

                      @Override
                      public int read() {
                          return last = 7;
                      }
                  }
              }
              """,
            """
              import java.io.InputStream;

              class BufferStream extends InputStream {
                  private final byte[] buffer;
                  private int position;
                  private byte last;

                  BufferStream(byte[] buffer) {
                      this.buffer = buffer;
                  }

                  @Override
                  public int read() {
                      if (position == buffer.length) {
                          return -1;
                      }
                      return buffer[position++] & 0xFF;
                  }

                  static class Ternary extends BufferStream {
                      Ternary(byte[] buffer) {
                          super(buffer);
                      }

                      @Override
                      public int read() {
                          byte[] bytes = new byte[1];
                          return bytes.length == 0 ? -1 : (bytes[0]) & 0xFF;
                      }
                  }

                  static class Assigning extends BufferStream {
                      private byte last;

                      Assigning(byte[] buffer) {
                          super(buffer);
                      }

                      @Override
                      public int read() {
                          return (last = 7) & 0xFF;
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void parenthesizedTernariesAreMaskedInside() {
        rewriteRun(
          spec -> spec.recipe(new InputStreamReadShouldReturnUnsignedBytes()),
          java(
            """
              import java.io.InputStream;

              class OneByte extends InputStream {
                  private byte value;
                  private boolean done;

                  @Override
                  public int read() {
                      return (done ? -1 : value);
                  }
              }
              """,
            """
              import java.io.InputStream;

              class OneByte extends InputStream {
                  private byte value;
                  private boolean done;

                  @Override
                  public int read() {
                      return (done ? -1 : value & 0xFF);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesReadsThatAreAlreadyUnsignedAndOtherMethods() {
        rewriteRun(
          spec -> spec.recipe(new InputStreamReadShouldReturnUnsignedBytes()),
          java(
            """
              import java.io.InputStream;
              import java.io.Reader;

              class Streams {
                  static class Masked extends InputStream {
                      private byte value;

                      @Override
                      public int read() {
                          return value & 0xFF;
                      }

                      @Override
                      public int read(byte[] target, int offset, int length) {
                          return value;
                      }

                      int peek() {
                          return value;
                      }
                  }

                  static class NotAStream {
                      private byte value;

                      public int read() {
                          return value;
                      }
                  }

                  static class Chars extends Reader {
                      private byte value;

                      @Override
                      public int read() {
                          return value;
                      }

                      @Override
                      public int read(char[] target, int offset, int length) {
                          return -1;
                      }

                      @Override
                      public void close() {
                      }
                  }

                  static class Lambda extends InputStream {
                      private byte value;

                      @Override
                      public int read() {
                          java.util.function.IntSupplier supplier = () -> {
                              return value;
                          };
                          return supplier.getAsInt();
                      }
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void iteratorNextThrowsNoSuchElementException() {
        rewriteRun(
          spec -> spec.recipe(new IteratorNextShouldThrowNoSuchElementException()),
          java(
            """
              import java.util.Iterator;

              class Countdown implements Iterator<Integer> {
                  private int remaining;

                  @Override
                  public boolean hasNext() {
                      return remaining > 0;
                  }

                  @Override
                  public Integer next() {
                      return remaining--;
                  }
              }
              """,
            """
              import java.util.Iterator;
              import java.util.NoSuchElementException;

              class Countdown implements Iterator<Integer> {
                  private int remaining;

                  @Override
                  public boolean hasNext() {
                      return remaining > 0;
                  }

                  @Override
                  public Integer next() {
                      if (!hasNext()) {
                          throw new NoSuchElementException();
                      }
                      return remaining--;
                  }
              }
              """
          )
        );
    }

    @Test
    void aGuardThatReturnsAValueThrowsInstead() {
        rewriteRun(
          spec -> spec.recipe(new IteratorNextShouldThrowNoSuchElementException()),
          java(
            """
              import java.util.Iterator;

              class Names implements Iterator<String> {
                  private final String[] names = {"a"};
                  private int index;

                  @Override
                  public boolean hasNext() {
                      return index < names.length;
                  }

                  @Override
                  public String next() {
                      if (!this.hasNext()) {
                          return null;
                      }
                      return names[index++];
                  }
              }
              """,
            """
              import java.util.Iterator;
              import java.util.NoSuchElementException;

              class Names implements Iterator<String> {
                  private final String[] names = {"a"};
                  private int index;

                  @Override
                  public boolean hasNext() {
                      return index < names.length;
                  }

                  @Override
                  public String next() {
                      if (!hasNext()) {
                          throw new NoSuchElementException();
                      }
                      return names[index++];
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesIteratorsThatAlreadyThrowOrDelegate() {
        rewriteRun(
          spec -> spec.recipe(new IteratorNextShouldThrowNoSuchElementException()),
          java(
            """
              import java.util.ArrayDeque;
              import java.util.Deque;
              import java.util.Iterator;
              import java.util.List;
              import java.util.NoSuchElementException;
              import java.util.Optional;

              class Iterators {
                  static class Throwing implements Iterator<String> {
                      private boolean done;

                      public boolean hasNext() {
                          return !done;
                      }

                      public String next() {
                          if (done) {
                              throw new NoSuchElementException("done");
                          }
                          done = true;
                          return "x";
                      }
                  }

                  static class Delegating implements Iterator<String> {
                      private final Iterator<String> inner = List.of("a").iterator();

                      public boolean hasNext() {
                          return inner.hasNext();
                      }

                      public String next() {
                          return inner.next().trim();
                      }
                  }

                  static class Popping implements Iterator<String> {
                      private final Deque<String> stack = new ArrayDeque<>();

                      public boolean hasNext() {
                          return !stack.isEmpty();
                      }

                      public String next() {
                          return stack.pop();
                      }
                  }

                  static class FromOptional implements Iterator<String> {
                      private Optional<String> value = Optional.of("a");

                      public boolean hasNext() {
                          return value.isPresent();
                      }

                      public String next() {
                          String result = value.get();
                          value = Optional.empty();
                          return result;
                      }
                  }

                  abstract static class Abstract implements Iterator<String> {
                      public abstract String next();
                  }

                  static class NotAnIterator {
                      String next() {
                          return null;
                      }
                  }

                  static class Overloaded implements Iterator<String> {
                      public boolean hasNext() {
                          return false;
                      }

                      public String next() {
                          throw new UnsupportedOperationException();
                      }

                      String next(int skip) {
                          return null;
                      }
                  }
              }
              """
          )
        );
    }
}
