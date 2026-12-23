package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class SynchronizationTest implements RewriteTest {

    @DocumentExample
    @Test
    void volatileCountersBecomeAtomics() {
        rewriteRun(
          spec -> spec.recipe(new VolatileCompoundOperationsShouldUseAtomics()),
          java(
            """
              class Stats {
                  private volatile int hits;
                  private static volatile long bytes = 0L;
                  private volatile int misses = 5;

                  void hit(int size) {
                      hits++;
                      ++hits;
                      this.hits--;
                      bytes += size;
                      bytes -= 1;
                      misses = misses + 1;
                      misses += 2;
                  }

                  int read() {
                      int before = hits++;
                      return before + hits + this.hits;
                  }

                  void reset() {
                      hits = 0;
                      int local = 0;
                      local++;
                      local += 2;
                      local = -hits;
                      boolean flag = !(local > 0);
                  }
              }
              """,
            """
              import java.util.concurrent.atomic.AtomicInteger;
              import java.util.concurrent.atomic.AtomicLong;

              class Stats {
                  private final AtomicInteger hits = new AtomicInteger();
                  private static final AtomicLong bytes = new AtomicLong(0L);
                  private final AtomicInteger misses = new AtomicInteger(5);

                  void hit(int size) {
                      hits.getAndIncrement();
                      hits.incrementAndGet();
                      this.hits.getAndDecrement();
                      bytes.addAndGet(size);
                      bytes.addAndGet(-(1));
                      misses.set(misses.get() + 1);
                      misses.addAndGet(2);
                  }

                  int read() {
                      int before = hits.getAndIncrement();
                      return before + hits.get() + this.hits.get();
                  }

                  void reset() {
                      hits.set(0);
                      int local = 0;
                      local++;
                      local += 2;
                      local = -hits.get();
                      boolean flag = !(local > 0);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesFieldsThatAreNotPrivateVolatileCountersOrUseOtherOperators() {
        rewriteRun(
          spec -> spec.recipe(new VolatileCompoundOperationsShouldUseAtomics()),
          java(
            """
              class Stats {
                  volatile int shared;
                  private volatile int onlyWritten;
                  private volatile int scaled = 1;
                  private volatile double average;
                  private int plain;
                  private volatile int chained;
                  @Deprecated
                  private volatile int annotated;

                  void update() {
                      shared++;
                      onlyWritten = 3;
                      scaled++;
                      scaled *= 2;
                      average++;
                      plain++;
                      chained++;
                      int copy = chained = 4;
                      annotated++;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void doubleCheckedLockingAssignsTheFieldLast() {
        rewriteRun(
          spec -> spec.recipe(new DoubleCheckedLockingShouldAssignLast()),
          java(
            """
              import java.util.ArrayList;
              import java.util.List;

              class Registry {
                  private static volatile List<String> names;

                  static List<String> names() {
                      if (names == null) {
                          synchronized (Registry.class) {
                              if (names == null) {
                                  names = new ArrayList<>();
                                  names.add("first");
                                  names.add("second");
                              }
                          }
                      }
                      return names;
                  }
              }
              """,
            """
              import java.util.ArrayList;
              import java.util.List;

              class Registry {
                  private static volatile List<String> names;

                  static List<String> names() {
                      if (names == null) {
                          synchronized (Registry.class) {
                              if (names == null) {
                                  List<String> namesLocal = new ArrayList<>();
                                  namesLocal.add("first");
                                  namesLocal.add("second");
                                  names = namesLocal;
                              }
                          }
                      }
                      return names;
                  }
              }
              """
          )
        );
    }

    @Test
    void doubleCheckedLockingWithQualifiedFieldIsFixed() {
        rewriteRun(
          spec -> spec.recipe(new DoubleCheckedLockingShouldAssignLast()),
          java(
            """
              import java.util.ArrayList;
              import java.util.List;

              class Registry {
                  private volatile List<String> names;

                  List<String> names() {
                      if (null == this.names) {
                          synchronized (this) {
                              if ((this.names == null)) {
                                  this.names = new ArrayList<>();
                                  this.names.add("first");
                                  int size = names.size();
                              }
                          }
                      }
                      return names;
                  }
              }
              """,
            """
              import java.util.ArrayList;
              import java.util.List;

              class Registry {
                  private volatile List<String> names;

                  List<String> names() {
                      if (null == this.names) {
                          synchronized (this) {
                              if ((this.names == null)) {
                                  List<String> namesLocal = new ArrayList<>();
                                  namesLocal.add("first");
                                  int size = namesLocal.size();
                                  this.names = namesLocal;
                              }
                          }
                      }
                      return names;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesLocksThatAlreadyAssignLastOrCannotBeMoved() {
        rewriteRun(
          spec -> spec.recipe(new DoubleCheckedLockingShouldAssignLast()),
          java(
            """
              import java.util.ArrayList;
              import java.util.List;

              class Registry {
                  private volatile List<String> last;
                  private volatile List<String> returns;
                  private volatile List<String> unrelated;
                  private final Object lock = new Object();

                  List<String> last() {
                      if (last == null) {
                          synchronized (lock) {
                              if (last == null) {
                                  List<String> list = new ArrayList<>();
                                  list.add("a");
                                  last = list;
                              }
                          }
                      }
                      return last;
                  }

                  List<String> returns() {
                      if (returns == null) {
                          synchronized (lock) {
                              if (returns == null) {
                                  returns = new ArrayList<>();
                                  if (returns.isEmpty()) {
                                      return returns;
                                  }
                              }
                          }
                      }
                      return returns;
                  }

                  List<String> throwsAfter() {
                      if (last == null) {
                          synchronized (lock) {
                              if (last == null) {
                                  last = new ArrayList<>();
                                  if (last.isEmpty()) {
                                      throw new IllegalStateException();
                                  }
                              }
                          }
                      }
                      return last;
                  }

                  void loops(List<String> items) {
                      for (String item : items) {
                          if (last == null) {
                              synchronized (lock) {
                                  if (last == null) {
                                      last = new ArrayList<>();
                                      if (last.isEmpty()) {
                                          break;
                                      }
                                  }
                              }
                          }
                          if (returns == null) {
                              synchronized (lock) {
                                  if (returns == null) {
                                      returns = new ArrayList<>();
                                      if (returns.isEmpty()) {
                                          continue;
                                      }
                                  }
                              }
                          }
                      }
                  }

                  void lambdaAndReassignment() {
                      if (last == null) {
                          synchronized (lock) {
                              if (last == null) {
                                  last = new ArrayList<>();
                                  Runnable later = () -> last.add("x");
                              }
                          }
                      }
                      if (returns == null) {
                          synchronized (lock) {
                              if (returns == null) {
                                  returns = new ArrayList<>();
                                  returns = new ArrayList<>(returns);
                              }
                          }
                      }
                      if (unrelated == null) {
                          synchronized (lock) {
                              if (unrelated == null) {
                                  unrelated = new ArrayList<>();
                                  System.out.println("no use of the field");
                              }
                          }
                      } else {
                          System.out.println("has an else");
                      }
                  }

                  void unrelated() {
                      if (unrelated == null) {
                          unrelated = new ArrayList<>();
                          unrelated.add("not locked");
                      }
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void overridesOfSynchronizedMethodsAreSynchronized() {
        rewriteRun(
          spec -> spec.recipe(new OverridesOfSynchronizedMethodsShouldBeSynchronized()),
          java(
            """
              class Account {
                  protected int balance;

                  public synchronized void deposit(int amount) {
                      balance += amount;
                  }

                  synchronized int balance() {
                      return balance;
                  }

                  public void close() {
                  }
              }

              class SavingsAccount extends Account {
                  @Override
                  public void deposit(int amount) {
                      balance += amount + 1;
                  }

                  @Override
                  int balance() {
                      return balance;
                  }

                  @Override
                  public void close() {
                  }
              }
              """,
            """
              class Account {
                  protected int balance;

                  public synchronized void deposit(int amount) {
                      balance += amount;
                  }

                  synchronized int balance() {
                      return balance;
                  }

                  public void close() {
                  }
              }

              class SavingsAccount extends Account {
                  @Override
                  public synchronized void deposit(int amount) {
                      balance += amount + 1;
                  }

                  @Override
                  synchronized int balance() {
                      return balance;
                  }

                  @Override
                  public void close() {
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void gettersAndSettersAreSynchronizedTogether() {
        rewriteRun(
          spec -> spec.recipe(new GettersAndSettersShouldBeSynchronizedInPairs()),
          java(
            """
              class Settings {
                  private String name;
                  private boolean active;
                  private int size;

                  public synchronized void setName(String name) {
                      this.name = name;
                  }

                  public String getName() {
                      return name;
                  }

                  public boolean isActive() {
                      return this.active;
                  }

                  public synchronized boolean other() {
                      return active;
                  }

                  synchronized void setActive(boolean active) {
                      this.active = active;
                  }

                  public synchronized int getSize() {
                      return size;
                  }

                  public synchronized void setSize(int size) {
                      this.size = size;
                  }
              }
              """,
            """
              class Settings {
                  private String name;
                  private boolean active;
                  private int size;

                  public synchronized void setName(String name) {
                      this.name = name;
                  }

                  public synchronized String getName() {
                      return name;
                  }

                  public synchronized boolean isActive() {
                      return this.active;
                  }

                  public synchronized boolean other() {
                      return active;
                  }

                  synchronized void setActive(boolean active) {
                      this.active = active;
                  }

                  public synchronized int getSize() {
                      return size;
                  }

                  public synchronized void setSize(int size) {
                      this.size = size;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesAccessorsThatDoMoreOrHaveNoPartner() {
        rewriteRun(
          spec -> spec.recipe(new GettersAndSettersShouldBeSynchronizedInPairs()),
          java(
            """
              class Settings {
                  private String name;
                  private String label;
                  private int size;
                  private static int count;

                  public synchronized void setName(String name) {
                      this.name = name.trim();
                  }

                  public String getName() {
                      return name;
                  }

                  public synchronized void setLabel(String label) {
                      this.label = label;
                  }

                  public int getSize() {
                      String local = "x";
                      return size;
                  }

                  public synchronized void setSize(int size, boolean log) {
                      this.size = size;
                  }

                  public static synchronized void setCount(int count) {
                      Settings.count = count;
                  }

                  public static int getCount() {
                      return count;
                  }

                  public String get() {
                      return label;
                  }

                  public synchronized void set(String other) {
                      this.label = other;
                  }

                  public boolean is() {
                      return label == null;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void readObjectIsNotSynchronized() {
        rewriteRun(
          spec -> spec.recipe(new ReadObjectShouldNotBeSynchronized()),
          java(
            """
              import java.io.IOException;
              import java.io.ObjectInputStream;
              import java.io.Serializable;

              class Session implements Serializable {
                  private synchronized void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
                      in.defaultReadObject();
                  }

                  synchronized void readObject(String other) {
                  }

                  synchronized void readObject() {
                  }
              }
              """,
            """
              import java.io.IOException;
              import java.io.ObjectInputStream;
              import java.io.Serializable;

              class Session implements Serializable {
                  private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
                      in.defaultReadObject();
                  }

                  synchronized void readObject(String other) {
                  }

                  synchronized void readObject() {
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void scheduledPoolMaximumSizeIsRemoved() {
        rewriteRun(
          spec -> spec.recipe(new ScheduledThreadPoolMaximumSizeShouldNotBeSet()),
          java(
            """
              import java.util.concurrent.ScheduledThreadPoolExecutor;
              import java.util.concurrent.ThreadPoolExecutor;

              class Pools {
                  void configure(ThreadPoolExecutor pool) {
                      ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(2);
                      scheduler.setMaximumPoolSize(10);
                      pool.setMaximumPoolSize(10);
                  }
              }
              """,
            """
              import java.util.concurrent.ScheduledThreadPoolExecutor;
              import java.util.concurrent.ThreadPoolExecutor;

              class Pools {
                  void configure(ThreadPoolExecutor pool) {
                      ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(2);
                      pool.setMaximumPoolSize(10);
                  }
              }
              """
          )
        );
    }
}
