package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class WaitAndThreadPoolTest implements RewriteTest {

    @DocumentExample
    @Test
    void waitIsCalledInALoop() {
        rewriteRun(
          spec -> spec.recipe(new WaitShouldBeCalledInALoop()),
          java(
            """
              import java.util.concurrent.TimeUnit;
              import java.util.concurrent.locks.Condition;

              class Mailbox {
                  private final Object lock = new Object();
                  private Condition notEmpty;
                  private String message;

                  String take() throws InterruptedException {
                      synchronized (lock) {
                          if (message == null) {
                              lock.wait();
                          }
                          return message;
                      }
                  }

                  synchronized String poll() throws InterruptedException {
                      if (message == null)
                          wait(1000);
                      return message;
                  }

                  void awaitMessage() throws InterruptedException {
                      if (message == null) {
                          notEmpty.await(1, TimeUnit.SECONDS);
                      }
                      if (message == null) {
                          notEmpty.awaitUninterruptibly();
                      }
                  }
              }
              """,
            """
              import java.util.concurrent.TimeUnit;
              import java.util.concurrent.locks.Condition;

              class Mailbox {
                  private final Object lock = new Object();
                  private Condition notEmpty;
                  private String message;

                  String take() throws InterruptedException {
                      synchronized (lock) {
                          while (message == null) {
                              lock.wait();
                          }
                          return message;
                      }
                  }

                  synchronized String poll() throws InterruptedException {
                      while (message == null)
                          wait(1000);
                      return message;
                  }

                  void awaitMessage() throws InterruptedException {
                      while (message == null) {
                          notEmpty.await(1, TimeUnit.SECONDS);
                      }
                      while (message == null) {
                          notEmpty.awaitUninterruptibly();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesWaitsThatAreAlreadyInALoopOrDoMore() {
        rewriteRun(
          spec -> spec.recipe(new WaitShouldBeCalledInALoop()),
          java(
            """
              import java.util.List;

              class Mailbox {
                  private String message;
                  private boolean running;

                  synchronized void loops(List<String> items) throws InterruptedException {
                      while (running) {
                          if (message == null) {
                              wait();
                          }
                      }
                      do {
                          if (message == null) wait();
                      } while (running);
                      for (int i = 0; i < 3; i++) {
                          if (message == null) wait();
                      }
                      for (String item : items) {
                          if (message == null) wait();
                      }
                  }

                  synchronized void others() throws InterruptedException {
                      if (message == null) {
                          wait();
                      } else {
                          notifyAll();
                      }
                      if (message == null) {
                          System.out.println("waiting");
                          wait();
                      }
                      if (message == null) {
                          notifyAll();
                      }
                      if (message == null) {
                      }
                  }

                  void inALambdaInALoop() {
                      while (running) {
                          Runnable waiter = () -> {
                              synchronized (this) {
                                  if (message == null) {
                                      try {
                                          wait();
                                      } catch (InterruptedException e) {
                                          Thread.currentThread().interrupt();
                                      }
                                  }
                              }
                          };
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void aLoopOutsideALambdaDoesNotCountAsALoopInside() {
        rewriteRun(
          spec -> spec.recipe(new WaitShouldBeCalledInALoop()),
          java(
            """
              import java.util.concurrent.Callable;

              class Mailbox {
                  private String message;
                  private boolean running;

                  void start() {
                      while (running) {
                          Callable<String> waiter = () -> {
                              synchronized (this) {
                                  if (message == null) {
                                      wait();
                                  }
                                  return message;
                              }
                          };
                      }
                  }
              }
              """,
            """
              import java.util.concurrent.Callable;

              class Mailbox {
                  private String message;
                  private boolean running;

                  void start() {
                      while (running) {
                          Callable<String> waiter = () -> {
                              synchronized (this) {
                                  while (message == null) {
                                      wait();
                                  }
                                  return message;
                              }
                          };
                      }
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void scheduledThreadPoolsHaveCoreThreads() {
        rewriteRun(
          spec -> spec.recipe(new ScheduledThreadPoolsShouldHaveCoreThreads()),
          java(
            """
              import java.util.concurrent.Executors;
              import java.util.concurrent.ScheduledExecutorService;
              import java.util.concurrent.ScheduledThreadPoolExecutor;

              class Scheduler {
                  ScheduledThreadPoolExecutor first = new ScheduledThreadPoolExecutor(0);
                  ScheduledThreadPoolExecutor named = new ScheduledThreadPoolExecutor(0, Executors.defaultThreadFactory());
                  ScheduledExecutorService factory = Executors.newScheduledThreadPool(0);
                  ScheduledExecutorService factoryWithThreads = Executors.newScheduledThreadPool(0, Executors.defaultThreadFactory());

                  void resize() {
                      first.setCorePoolSize(0);
                  }
              }
              """,
            """
              import java.util.concurrent.Executors;
              import java.util.concurrent.ScheduledExecutorService;
              import java.util.concurrent.ScheduledThreadPoolExecutor;

              class Scheduler {
                  ScheduledThreadPoolExecutor first = new ScheduledThreadPoolExecutor(1);
                  ScheduledThreadPoolExecutor named = new ScheduledThreadPoolExecutor(1, Executors.defaultThreadFactory());
                  ScheduledExecutorService factory = Executors.newScheduledThreadPool(1);
                  ScheduledExecutorService factoryWithThreads = Executors.newScheduledThreadPool(1, Executors.defaultThreadFactory());

                  void resize() {
                      first.setCorePoolSize(1);
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesPoolsWithCoreThreadsAndOtherPools() {
        rewriteRun(
          spec -> spec.recipe(new ScheduledThreadPoolsShouldHaveCoreThreads()),
          java(
            """
              import java.util.concurrent.Executors;
              import java.util.concurrent.LinkedBlockingQueue;
              import java.util.concurrent.ScheduledThreadPoolExecutor;
              import java.util.concurrent.ThreadPoolExecutor;
              import java.util.concurrent.TimeUnit;

              class Scheduler {
                  int size = 0;
                  ScheduledThreadPoolExecutor sized = new ScheduledThreadPoolExecutor(2);
                  ScheduledThreadPoolExecutor variable = new ScheduledThreadPoolExecutor(size);
                  ScheduledThreadPoolExecutor subclass = new ScheduledThreadPoolExecutor(0) {
                  };
                  ThreadPoolExecutor plain = new ThreadPoolExecutor(0, 4, 1, TimeUnit.SECONDS, new LinkedBlockingQueue<>());

                  void resize() {
                      plain.setCorePoolSize(0);
                      sized.setCorePoolSize(3);
                      Executors.newFixedThreadPool(1);
                  }
              }
              """
          )
        );
    }
}
