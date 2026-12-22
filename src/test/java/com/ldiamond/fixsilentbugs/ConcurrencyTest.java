package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class ConcurrencyTest implements RewriteTest {

    @DocumentExample
    @Test
    void doubleCheckedLockingFieldBecomesVolatile() {
        rewriteRun(
          spec -> spec.recipe(new DoubleCheckedLockingFieldsMustBeVolatile()),
          java(
            """
              import java.util.ArrayList;

              class Registry {
                  private static ArrayList<String> resource;
                  private Object helper;
                  private final Object lock = new Object();

                  public static ArrayList<String> getInstance() {
                      if (resource == null) {
                          synchronized (Registry.class) {
                              if (resource == null)
                                  resource = new ArrayList<>();
                          }
                      }
                      return resource;
                  }

                  Object helper() {
                      if (null == this.helper) {
                          synchronized (lock) {
                              if ((this.helper == null)) {
                                  this.helper = new Object();
                              }
                          }
                      }
                      return helper;
                  }
              }
              """,
            """
              import java.util.ArrayList;

              class Registry {
                  private static volatile ArrayList<String> resource;
                  private volatile Object helper;
                  private final Object lock = new Object();

                  public static ArrayList<String> getInstance() {
                      if (resource == null) {
                          synchronized (Registry.class) {
                              if (resource == null)
                                  resource = new ArrayList<>();
                          }
                      }
                      return resource;
                  }

                  Object helper() {
                      if (null == this.helper) {
                          synchronized (lock) {
                              if ((this.helper == null)) {
                                  this.helper = new Object();
                              }
                          }
                      }
                      return helper;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesCorrectOrDifferentLockingAlone() {
        rewriteRun(
          spec -> spec.recipe(new DoubleCheckedLockingFieldsMustBeVolatile()),
          java(
            """
              class Holder {
                  private volatile Object already;
                  private Object singleCheck;
                  Object other;
                  Object withElse;

                  Object already() {
                      if (already == null) {
                          synchronized (this) {
                              if (already == null) {
                                  already = new Object();
                              }
                          }
                      }
                      return already;
                  }

                  synchronized Object singleCheck() {
                      if (singleCheck == null) {
                          singleCheck = new Object();
                      }
                      return singleCheck;
                  }

                  Object differentFields() {
                      if (singleCheck == null) {
                          synchronized (this) {
                              if (other == null) {
                                  other = new Object();
                              }
                          }
                      }
                      return other;
                  }

                  Object notSynchronized(Object local) {
                      if (local == null) {
                          if (local == null) {
                              local = new Object();
                          }
                      }
                      if (withElse == null) {
                          synchronized (this) {
                              if (withElse == null) {
                                  withElse = new Object();
                              }
                          }
                      } else {
                          return withElse;
                      }
                      if (other != null) {
                          synchronized (this) {
                              if (other != null) {
                                  other = null;
                              }
                          }
                      }
                      return local;
                  }

                  static class Nested {
                      private Object inner;

                      Object inner() {
                          if (inner == null) {
                              synchronized (this) {
                                  if (inner == null) {
                                      inner = new Object();
                                  }
                              }
                          }
                          return inner;
                      }
                  }
              }
              """,
            """
              class Holder {
                  private volatile Object already;
                  private Object singleCheck;
                  Object other;
                  Object withElse;

                  Object already() {
                      if (already == null) {
                          synchronized (this) {
                              if (already == null) {
                                  already = new Object();
                              }
                          }
                      }
                      return already;
                  }

                  synchronized Object singleCheck() {
                      if (singleCheck == null) {
                          singleCheck = new Object();
                      }
                      return singleCheck;
                  }

                  Object differentFields() {
                      if (singleCheck == null) {
                          synchronized (this) {
                              if (other == null) {
                                  other = new Object();
                              }
                          }
                      }
                      return other;
                  }

                  Object notSynchronized(Object local) {
                      if (local == null) {
                          if (local == null) {
                              local = new Object();
                          }
                      }
                      if (withElse == null) {
                          synchronized (this) {
                              if (withElse == null) {
                                  withElse = new Object();
                              }
                          }
                      } else {
                          return withElse;
                      }
                      if (other != null) {
                          synchronized (this) {
                              if (other != null) {
                                  other = null;
                              }
                          }
                      }
                      return local;
                  }

                  static class Nested {
                      private volatile Object inner;

                      Object inner() {
                          if (inner == null) {
                              synchronized (this) {
                                  if (inner == null) {
                                      inner = new Object();
                                  }
                              }
                          }
                          return inner;
                      }
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void staticFormatsAndCalendarsBecomeThreadLocal() {
        rewriteRun(
          spec -> spec.recipe(new StaticFormatsAndCalendarsMustBeThreadLocal()),
          java(
            """
              import java.text.DecimalFormat;
              import java.text.SimpleDateFormat;
              import java.util.Calendar;
              import java.util.Date;

              class Report {
                  private static SimpleDateFormat format = new SimpleDateFormat("HH-mm-ss");
                  private static final Calendar calendar = Calendar.getInstance();
                  private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");

                  String time(Date date) {
                      return format.format(date);
                  }

                  int year(Date date) {
                      Report.calendar.setTime(date);
                      return calendar.get(Calendar.YEAR);
                  }

                  static String money(double amount) {
                      return MONEY.format(amount);
                  }
              }
              """,
            """
              import java.text.DecimalFormat;
              import java.text.SimpleDateFormat;
              import java.util.Calendar;
              import java.util.Date;

              class Report {
                  private static ThreadLocal<SimpleDateFormat> format = ThreadLocal.withInitial(() -> new SimpleDateFormat("HH-mm-ss"));
                  private static final ThreadLocal<Calendar> calendar = ThreadLocal.withInitial(() -> Calendar.getInstance());
                  private static final ThreadLocal<DecimalFormat> MONEY = ThreadLocal.withInitial(() -> new DecimalFormat("#,##0.00"));

                  String time(Date date) {
                      return format.get().format(date);
                  }

                  int year(Date date) {
                      Report.calendar.get().setTime(date);
                      return calendar.get().get(Calendar.YEAR);
                  }

                  static String money(double amount) {
                      return MONEY.get().format(amount);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesFieldsThatCannotSafelyBecomeThreadLocal() {
        rewriteRun(
          spec -> spec.recipe(new StaticFormatsAndCalendarsMustBeThreadLocal()),
          java(
            """
              import java.text.SimpleDateFormat;
              import java.util.Calendar;
              import java.util.Date;

              class Report {
                  public static final SimpleDateFormat SHARED = new SimpleDateFormat("yyyy");
                  private static SimpleDateFormat reassigned = new SimpleDateFormat("yyyy");
                  private static final SimpleDateFormat guarded = new SimpleDateFormat("yyyy");
                  private static SimpleDateFormat uninitialized;
                  private static SimpleDateFormat first = new SimpleDateFormat("yyyy"), second = new SimpleDateFormat("MM");
                  @Deprecated
                  private static final SimpleDateFormat annotated = new SimpleDateFormat("yyyy");
                  private final Calendar perInstance = Calendar.getInstance();
                  private static final Date notAFormat = new Date();

                  void reset() {
                      reassigned = new SimpleDateFormat("MM");
                  }

                  String guarded(Date date) {
                      synchronized (guarded) {
                          return guarded.format(date);
                      }
                  }

                  void local() {
                      SimpleDateFormat local = new SimpleDateFormat("yyyy");
                  }
              }
              """
          )
        );
    }

    @Test
    void compositeRecipeRunsBothFixes() {
        rewriteRun(
          spec -> spec.recipeFromResources("com.ldiamond.fixsilentbugs.FixSilentConcurrencyBugs"),
          java(
            """
              import java.text.SimpleDateFormat;

              class Clock {
                  private static SimpleDateFormat format = new SimpleDateFormat("HH");
                  private static Clock instance;

                  static Clock get() {
                      if (instance == null) {
                          synchronized (Clock.class) {
                              if (instance == null) {
                                  instance = new Clock();
                              }
                          }
                      }
                      return instance;
                  }

                  String hour(java.util.Date date) {
                      return format.format(date);
                  }
              }
              """,
            """
              import java.text.SimpleDateFormat;

              class Clock {
                  private static ThreadLocal<SimpleDateFormat> format = ThreadLocal.withInitial(() -> new SimpleDateFormat("HH"));
                  private static volatile Clock instance;

                  static Clock get() {
                      if (instance == null) {
                          synchronized (Clock.class) {
                              if (instance == null) {
                                  instance = new Clock();
                              }
                          }
                      }
                      return instance;
                  }

                  String hour(java.util.Date date) {
                      return format.get().format(date);
                  }
              }
              """
          )
        );
    }
}
