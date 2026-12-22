package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class LoggingTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion().classpath("slf4j-api", "log4j-api"));
    }

    @DocumentExample
    @Test
    void addsCaughtExceptionToErrorLogs() {
        rewriteRun(
          spec -> spec.recipe(new CatchBlockErrorLogsMustIncludeException()),
          java(
            """
              import org.slf4j.Logger;
              import org.slf4j.LoggerFactory;

              class PaymentService {
                  private static final Logger logger = LoggerFactory.getLogger(PaymentService.class);

                  void pay(String orderId) {
                      try {
                          charge(orderId);
                      } catch (IllegalStateException e) {
                          logger.error("That didnt work " + e.getMessage());
                          logger.error("Payment {} failed", orderId);
                          if (orderId.isEmpty()) {
                              logger.error("really didnt work");
                          }
                      }
                  }

                  void charge(String orderId) {
                  }
              }
              """,
            """
              import org.slf4j.Logger;
              import org.slf4j.LoggerFactory;

              class PaymentService {
                  private static final Logger logger = LoggerFactory.getLogger(PaymentService.class);

                  void pay(String orderId) {
                      try {
                          charge(orderId);
                      } catch (IllegalStateException e) {
                          logger.error("That didnt work " + e.getMessage(), e);
                          logger.error("Payment {} failed", orderId, e);
                          if (orderId.isEmpty()) {
                              logger.error("really didnt work", e);
                          }
                      }
                  }

                  void charge(String orderId) {
                  }
              }
              """
          )
        );
    }

    @Test
    void addsCaughtExceptionToLog4jErrorLogs() {
        rewriteRun(
          spec -> spec.recipe(new CatchBlockErrorLogsMustIncludeException()),
          java(
            """
              import org.apache.logging.log4j.LogManager;
              import org.apache.logging.log4j.Logger;

              class Importer {
                  private static final Logger log = LogManager.getLogger();

                  void load() {
                      try {
                          Integer.parseInt("x");
                      } catch (NumberFormatException | NullPointerException problem) {
                          log.error("Import failed");
                      }
                  }
              }
              """,
            """
              import org.apache.logging.log4j.LogManager;
              import org.apache.logging.log4j.Logger;

              class Importer {
                  private static final Logger log = LogManager.getLogger();

                  void load() {
                      try {
                          Integer.parseInt("x");
                      } catch (NumberFormatException | NullPointerException problem) {
                          log.error("Import failed", problem);
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesLogsThatAlreadyHaveAnExceptionOrAreOutsideTheCatch() {
        rewriteRun(
          spec -> spec.recipe(new CatchBlockErrorLogsMustIncludeException()),
          java(
            """
              import org.slf4j.Logger;
              import org.slf4j.LoggerFactory;

              class Worker {
                  private static final Logger logger = LoggerFactory.getLogger(Worker.class);

                  void run() {
                      logger.error("Not in a catch block");
                      try {
                          work();
                      } catch (RuntimeException e) {
                          logger.error("Already logged", e);
                          logger.error("Logged as the cause", new IllegalStateException("wrapped", e));
                          logger.warn("Only errors are changed");
                          Runnable later = () -> logger.error("Runs after the catch block");
                          new Thread() {
                              @Override
                              public void run() {
                                  logger.error("In an anonymous class");
                              }
                          }.start();
                      } finally {
                          logger.error("In finally");
                      }
                  }

                  void work() {
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void removesPrintStackTraceOfLoggedException() {
        rewriteRun(
          spec -> spec.recipe(new RemovePrintStackTraceOfLoggedException()),
          java(
            """
              import org.slf4j.Logger;
              import org.slf4j.LoggerFactory;

              class Importer {
                  private static final Logger logger = LoggerFactory.getLogger(Importer.class);

                  void load() {
                      try {
                          Integer.parseInt("x");
                      } catch (NumberFormatException e) {
                          logger.error("Import failed", e);
                          e.printStackTrace();
                      }
                  }
              }
              """,
            """
              import org.slf4j.Logger;
              import org.slf4j.LoggerFactory;

              class Importer {
                  private static final Logger logger = LoggerFactory.getLogger(Importer.class);

                  void load() {
                      try {
                          Integer.parseInt("x");
                      } catch (NumberFormatException e) {
                          logger.error("Import failed", e);
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void removesPrintStackTraceAfterJavaUtilLogging() {
        rewriteRun(
          spec -> spec.recipe(new RemovePrintStackTraceOfLoggedException()),
          java(
            """
              import java.util.logging.Level;
              import java.util.logging.Logger;

              class Importer {
                  private static final Logger LOG = Logger.getLogger("importer");

                  void load() {
                      try {
                          Integer.parseInt("x");
                      } catch (NumberFormatException e) {
                          e.printStackTrace();
                          LOG.log(Level.SEVERE, "Import failed", e);
                      }
                  }
              }
              """,
            """
              import java.util.logging.Level;
              import java.util.logging.Logger;

              class Importer {
                  private static final Logger LOG = Logger.getLogger("importer");

                  void load() {
                      try {
                          Integer.parseInt("x");
                      } catch (NumberFormatException e) {
                          LOG.log(Level.SEVERE, "Import failed", e);
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsPrintStackTraceWhenTheExceptionIsNotLogged() {
        rewriteRun(
          spec -> spec.recipe(new RemovePrintStackTraceOfLoggedException()),
          java(
            """
              import org.slf4j.Logger;
              import org.slf4j.LoggerFactory;

              class Importer {
                  private static final Logger logger = LoggerFactory.getLogger(Importer.class);

                  void load(String name) {
                      try {
                          Integer.parseInt(name);
                      } catch (NumberFormatException e) {
                          logger.error("Import of {} failed", name);
                          e.printStackTrace();
                      }
                      try {
                          Integer.parseInt(name);
                      } catch (NumberFormatException e) {
                          RuntimeException other = new RuntimeException(e);
                          logger.error("Import failed", other);
                          e.printStackTrace();
                          System.out.println(e);
                      }
                  }
              }
              """
          )
        );
    }
}
