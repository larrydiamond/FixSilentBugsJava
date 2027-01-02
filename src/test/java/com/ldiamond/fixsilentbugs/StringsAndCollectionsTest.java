package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.javaVersion;

class StringsAndCollectionsTest implements RewriteTest {

    @DocumentExample
    @Test
    void simpleStringFormatsBecomeConcatenations() {
        rewriteRun(
          spec -> spec.recipe(new SimpleStringFormatsShouldBeConcatenations()),
          java(
            """
              class Labels {
                  String labels(User user, String directory, String filename, String key, int value, int a, int b) {
                      String name = String.format("%s", user.getName());
                      String path = String.format("%s/%s", directory, filename);
                      String label = String.format("%s: %s", key, value);
                      String percent = String.format("%s%% done", value);
                      String sum = String.format("total %s", a + b);
                      String quoted = String.format("\\"%s\\"", key);
                      return String.format("[%s]", name).trim() + path + label + percent + sum + quoted;
                  }

                  interface User {
                      String getName();
                  }
              }
              """,
            """
              class Labels {
                  String labels(User user, String directory, String filename, String key, int value, int a, int b) {
                      String name = String.valueOf(user.getName());
                      String path = directory + "/" + filename;
                      String label = key + ": " + value;
                      String percent = value + "% done";
                      String sum = "total " + (a + b);
                      String quoted = "\\"" + key + "\\"";
                      return ("[" + name + "]").trim() + path + label + percent + sum + quoted;
                  }

                  interface User {
                      String getName();
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesFormatsThatDoMoreThanConcatenate() {
        rewriteRun(
          spec -> spec.recipe(new SimpleStringFormatsShouldBeConcatenations()),
          java(
            """
              import java.util.Formattable;
              import java.util.Formatter;
              import java.util.Locale;

              class Labels {
                  String labels(String name, double amount, int count, String[] names, Fancy fancy, String format, char[] chars) {
                      String price = String.format("%.2f", amount);
                      String hex = String.format("0x%08X", count);
                      String table = String.format("%-20s %5d", name, count);
                      String twoInARow = String.format("%s%s", count, count);
                      String line = String.format("%s%n", name);
                      String localized = String.format(Locale.ROOT, "%s", name);
                      String spread = String.format("%s", (Object[]) names);
                      String array = String.format("%s", names);
                      String characters = String.format("%s", chars);
                      String formattable = String.format("%s", fancy);
                      String nullValue = String.format("%s", null);
                      String dynamic = String.format(format, name);
                      String noPlaceholder = String.format("constant");
                      String missingArgument = String.format("%s and %s", name);
                      String unicode = String.format("\\u0025s", name);
                      String template = String.format("#{%s}", name);
                      String textBlock = String.format(\"""
                          %s\""", name);
                      return price + hex + table + twoInARow + line + localized + spread + array + characters + formattable +
                             nullValue + dynamic + noPlaceholder + missingArgument + unicode + template + textBlock;
                  }

                  abstract static class Fancy implements Formattable {
                      public void formatTo(Formatter formatter, int flags, int width, int precision) {
                      }
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void stringBuilderEmptinessUsesIsEmpty() {
        rewriteRun(
          spec -> spec.recipe(new StringBuilderEmptinessShouldUseIsEmpty()),
          java(
            """
              class Builders {
                  boolean checks(StringBuilder sb, StringBuffer buffer) {
                      boolean a = "".equals(sb.toString());
                      boolean b = sb.toString().isEmpty();
                      boolean c = sb.toString().equals("");
                      boolean d = sb.length() == 0;
                      boolean e = 0 == buffer.length();
                      boolean f = sb.length() != 0;
                      boolean g = sb.length() > 0;
                      boolean h = 0 < buffer.length();
                      boolean i = sb.toString().length() == 0;
                      return a && b && c && d && e && f && g && h && i;
                  }
              }
              """,
            """
              class Builders {
                  boolean checks(StringBuilder sb, StringBuffer buffer) {
                      boolean a = sb.isEmpty();
                      boolean b = sb.isEmpty();
                      boolean c = sb.isEmpty();
                      boolean d = sb.isEmpty();
                      boolean e = buffer.isEmpty();
                      boolean f = !sb.isEmpty();
                      boolean g = !sb.isEmpty();
                      boolean h = !buffer.isEmpty();
                      boolean i = sb.isEmpty();
                      return a && b && c && d && e && f && g && h && i;
                  }
              }
              """,
            spec -> spec.markers(javaVersion(17))
          )
        );
    }

    @Test
    void leavesOtherLengthChecksAndOlderJava() {
        rewriteRun(
          spec -> spec.recipe(new StringBuilderEmptinessShouldUseIsEmpty()),
          java(
            """
              class Builders {
                  boolean checks(StringBuilder sb, String text, CharSequence sequence) {
                      boolean a = sb.length() == 1;
                      boolean b = sb.length() < 0;
                      boolean c = sb.length() >= 0;
                      boolean d = text.length() == 0;
                      boolean e = "".equals(text);
                      boolean f = "x".equals(sb.toString());
                      boolean g = sequence.length() == 0;
                      boolean h = sb.toString().equals("x");
                      boolean i = text.isEmpty();
                      boolean j = 0 > sb.length();
                      return a && b && c && d && e && f && g && h && i && j;
                  }
              }
              """
          ),
          java(
            """
              class OldBuilders {
                  boolean check(StringBuilder sb) {
                      return sb.length() == 0;
                  }
              }
              """,
            spec -> spec.markers(javaVersion(11))
          )
        );
    }

    @DocumentExample
    @Test
    void collectionsAreNotStreamedOnlyForForEach() {
        rewriteRun(
          spec -> spec.recipe(new CollectionsShouldNotBeStreamedOnlyForForEach()),
          java(
            """
              import java.util.List;
              import java.util.Set;

              class Printer {
                  void print(List<String> identifiers, Set<Integer> numbers) {
                      identifiers.stream().forEach(System.out::println);
                      numbers.stream().forEach(n -> System.out.println(n + 1));
                  }
              }
              """,
            """
              import java.util.List;
              import java.util.Set;

              class Printer {
                  void print(List<String> identifiers, Set<Integer> numbers) {
                      identifiers.forEach(System.out::println);
                      numbers.forEach(n -> System.out.println(n + 1));
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesStreamsThatDoMoreThanForEach() {
        rewriteRun(
          spec -> spec.recipe(new CollectionsShouldNotBeStreamedOnlyForForEach()),
          java(
            """
              import java.util.Arrays;
              import java.util.List;
              import java.util.stream.Stream;

              class Printer {
                  void print(List<String> identifiers, String[] names, Stream<String> stream) {
                      identifiers.parallelStream().forEach(System.out::println);
                      identifiers.stream().filter(s -> !s.isEmpty()).forEach(System.out::println);
                      identifiers.stream().forEachOrdered(System.out::println);
                      Arrays.stream(names).forEach(System.out::println);
                      stream.forEach(System.out::println);
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void hashCollectionsAreSizedWithFactoryMethods() {
        rewriteRun(
          spec -> spec.recipe(new HashCollectionsShouldBeSizedWithFactoryMethods())
            .afterTypeValidationOptions(TypeValidation.none()),
          java(
            """
              import java.util.HashMap;
              import java.util.HashSet;
              import java.util.LinkedHashMap;
              import java.util.LinkedHashSet;
              import java.util.Map;
              import java.util.Set;
              import java.util.WeakHashMap;

              class Registry {
                  private static final int KNOWN_CAPACITY = 1_000_000;

                  Map<String, Integer> map = new HashMap<>(KNOWN_CAPACITY);
                  Set<String> set = new HashSet<>(KNOWN_CAPACITY);
                  Map<String, Integer> linked = new LinkedHashMap<String, Integer>(16);
                  Set<String> linkedSet = new LinkedHashSet<>(16);
                  Map<Object, String> weak = new WeakHashMap<>(16);
              }
              """,
            """
              import java.util.HashMap;
              import java.util.HashSet;
              import java.util.LinkedHashMap;
              import java.util.LinkedHashSet;
              import java.util.Map;
              import java.util.Set;
              import java.util.WeakHashMap;

              class Registry {
                  private static final int KNOWN_CAPACITY = 1_000_000;

                  Map<String, Integer> map = HashMap.newHashMap(KNOWN_CAPACITY);
                  Set<String> set = HashSet.newHashSet(KNOWN_CAPACITY);
                  Map<String, Integer> linked = LinkedHashMap.<String, Integer>newLinkedHashMap(16);
                  Set<String> linkedSet = LinkedHashSet.newLinkedHashSet(16);
                  Map<Object, String> weak = WeakHashMap.newWeakHashMap(16);
              }
              """,
            spec -> spec.markers(javaVersion(21))
          )
        );
    }

    @Test
    void leavesOtherConstructorsAndOlderJava() {
        rewriteRun(
          spec -> spec.recipe(new HashCollectionsShouldBeSizedWithFactoryMethods()),
          java(
            """
              import java.util.ArrayList;
              import java.util.HashMap;
              import java.util.List;
              import java.util.Map;
              import java.util.TreeMap;

              class Registry {
                  Map<String, Integer> loadFactor = new HashMap<>(16, 0.5f);
                  Map<String, Integer> copy = new HashMap<>(loadFactor);
                  Map<String, Integer> empty = new HashMap<>();
                  Map<String, Integer> anonymous = new HashMap<>(16) {
                  };
                  List<String> list = new ArrayList<>(16);
                  Map<String, Integer> tree = new TreeMap<>();
              }
              """,
            spec -> spec.markers(javaVersion(21))
          ),
          java(
            """
              import java.util.HashMap;
              import java.util.Map;

              class OldRegistry {
                  Map<String, Integer> map = new HashMap<>(16);
              }
              """,
            spec -> spec.markers(javaVersion(17))
          )
        );
    }
}
