package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class SpringAndJpaAnnotationsTest implements RewriteTest {

    @DocumentExample
    @Test
    void privateRequestMappingMethodsBecomePublic() {
        rewriteRun(
          spec -> spec.recipe(new RequestMappingMethodsMustNotBePrivate()),
          java(
            """
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.PostMapping;
              import org.springframework.web.bind.annotation.RequestMapping;
              import org.springframework.web.bind.annotation.RestController;

              @RestController
              class OrderController {
                  @GetMapping("/orders")
                  private String list() {
                      return "orders";
                  }

                  @PostMapping("/orders")
                  private static String create() {
                      return "created";
                  }

                  @RequestMapping("/health")
                  String health() {
                      return "ok";
                  }

                  private String helper() {
                      return "x";
                  }
              }
              """,
            """
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.PostMapping;
              import org.springframework.web.bind.annotation.RequestMapping;
              import org.springframework.web.bind.annotation.RestController;

              @RestController
              class OrderController {
                  @GetMapping("/orders")
                  public String list() {
                      return "orders";
                  }

                  @PostMapping("/orders")
                  public static String create() {
                      return "created";
                  }

                  @RequestMapping("/health")
                  String health() {
                      return "ok";
                  }

                  private String helper() {
                      return "x";
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void configurationClassesAreNotFinal() {
        rewriteRun(
          spec -> spec.recipe(new ConfigurationClassesMustNotBeFinal()),
          java(
            """
              import org.springframework.context.annotation.Configuration;

              @Configuration
              public final class AppConfig {
              }
              """,
            """
              import org.springframework.context.annotation.Configuration;

              @Configuration
              public class AppConfig {
              }
              """
          ),
          java(
            """
              import org.springframework.context.annotation.Configuration;

              @Configuration
              final class OnlyFinal {
              }
              """,
            """
              import org.springframework.context.annotation.Configuration;

              @Configuration
              class OnlyFinal {
              }
              """
          ),
          java(
            """
              import org.springframework.context.annotation.Configuration;

              @Configuration(proxyBeanMethods = true, value = "beans")
              final public class Proxied {
              }
              """,
            """
              import org.springframework.context.annotation.Configuration;

              @Configuration(proxyBeanMethods = true, value = "beans")
              public class Proxied {
              }
              """
          )
        );
    }

    @Test
    void leavesLiteConfigurationAndOtherFinalClasses() {
        rewriteRun(
          spec -> spec.recipe(new ConfigurationClassesMustNotBeFinal()),
          java(
            """
              import org.springframework.context.annotation.Configuration;
              import org.springframework.stereotype.Component;

              @Configuration(proxyBeanMethods = false)
              final class LiteConfig {
              }

              @Component
              final class Helper {
              }

              @Deprecated
              final class NotConfiguration {
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void jpaEntitiesAndTheirMethodsAreNotFinal() {
        rewriteRun(
          spec -> spec.recipe(new JpaEntitiesMustNotBeFinal()),
          java(
            """
              import jakarta.persistence.Entity;
              import jakarta.persistence.Id;

              @Entity
              public final class Customer {
                  @Id
                  private Long id;
                  private String name;

                  public final String getName() {
                      return name;
                  }

                  private final String secret() {
                      return "s";
                  }

                  public static final Customer empty() {
                      return null;
                  }
              }
              """,
            """
              import jakarta.persistence.Entity;
              import jakarta.persistence.Id;

              @Entity
              public class Customer {
                  @Id
                  private Long id;
                  private String name;

                  public String getName() {
                      return name;
                  }

                  private final String secret() {
                      return "s";
                  }

                  public static final Customer empty() {
                      return null;
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesFinalClassesThatAreNotEntities() {
        rewriteRun(
          spec -> spec.recipe(new JpaEntitiesMustNotBeFinal()),
          java(
            """
              final class Money {
                  public final long cents() {
                      return 0;
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void transactionalMethodsRollBackForCheckedExceptions() {
        rewriteRun(
          spec -> spec.recipe(new TransactionalMethodsShouldRollBackForCheckedExceptions()),
          java(
            """
              import java.io.IOException;
              import org.springframework.transaction.annotation.Propagation;
              import org.springframework.transaction.annotation.Transactional;

              class OrderService {
                  @Transactional
                  public void save() throws IOException {
                  }

                  @Transactional(propagation = Propagation.REQUIRES_NEW)
                  public void audit() throws Exception {
                  }

                  @Transactional("orders")
                  public void archive() throws InterruptedException {
                  }

                  @Transactional()
                  public void empty() throws Exception {
                  }
              }
              """,
            """
              import java.io.IOException;
              import org.springframework.transaction.annotation.Propagation;
              import org.springframework.transaction.annotation.Transactional;

              class OrderService {
                  @Transactional(rollbackFor = Exception.class)
                  public void save() throws IOException {
                  }

                  @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
                  public void audit() throws Exception {
                  }

                  @Transactional(value = "orders", rollbackFor = Exception.class)
                  public void archive() throws InterruptedException {
                  }

                  @Transactional(rollbackFor = Exception.class)
                  public void empty() throws Exception {
                  }
              }
              """
          )
        );
    }

    @Test
    void classLevelTransactionalRollsBackWhenAMethodThrowsCheckedExceptions() {
        rewriteRun(
          spec -> spec.recipe(new TransactionalMethodsShouldRollBackForCheckedExceptions()),
          java(
            """
              import java.io.IOException;
              import org.springframework.transaction.annotation.Transactional;

              @Transactional
              class ImportService {
                  public void load() throws IOException {
                  }
              }
              """,
            """
              import java.io.IOException;
              import org.springframework.transaction.annotation.Transactional;

              @Transactional(rollbackFor = Exception.class)
              class ImportService {
                  public void load() throws IOException {
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesTransactionsWithoutCheckedExceptionsOrWithRollbackRules() {
        rewriteRun(
          spec -> spec.recipe(new TransactionalMethodsShouldRollBackForCheckedExceptions()),
          java(
            """
              import java.io.IOException;
              import org.springframework.transaction.annotation.Transactional;

              @Transactional
              class OrderService {
                  public void unchecked() throws IllegalStateException {
                  }

                  @Transactional(noRollbackFor = IOException.class)
                  public void keep() throws IOException {
                  }

                  @Transactional(rollbackFor = IOException.class)
                  public void already() throws IOException {
                  }

                  private void hidden() throws IOException {
                  }
              }

              class PaymentService {
                  @Transactional
                  public void pay() {
                  }

                  @Transactional
                  public void refund() throws IllegalArgumentException {
                  }

                  @Deprecated
                  public void old() throws IOException {
                  }
              }

              @Transactional
              class ReportService {
                  @Transactional(readOnly = true, noRollbackFor = IOException.class)
                  public void read() throws IOException {
                  }

                  public void plain() {
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void redundantResponseBodyIsRemoved() {
        rewriteRun(
          spec -> spec.recipe(new RemoveResponseBodyInRestController()),
          java(
            """
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.ResponseBody;
              import org.springframework.web.bind.annotation.RestController;

              @RestController
              class OrderController {
                  @GetMapping("/orders")
                  @ResponseBody
                  public String list() {
                      return "orders";
                  }
              }
              """,
            """
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.RestController;

              @RestController
              class OrderController {
                  @GetMapping("/orders")
                  public String list() {
                      return "orders";
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsResponseBodyInPlainControllers() {
        rewriteRun(
          spec -> spec.recipe(new RemoveResponseBodyInRestController()),
          java(
            """
              import org.springframework.stereotype.Controller;
              import org.springframework.web.bind.annotation.GetMapping;
              import org.springframework.web.bind.annotation.ResponseBody;

              @Controller
              class PageController {
                  @GetMapping("/data")
                  @ResponseBody
                  public String data() {
                      return "data";
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void constraintsAreRemovedFromStaticFields() {
        rewriteRun(
          spec -> spec.recipe(new BeanValidationConstraintsShouldNotBeOnStaticFields()),
          java(
            """
              import jakarta.validation.Valid;
              import jakarta.validation.constraints.NotNull;
              import jakarta.validation.constraints.Size;

              class Settings {
                  @NotNull
                  @Size(max = 10)
                  static String region;

                  @Valid
                  private static Settings defaults;

                  @NotNull
                  private String name;

                  @Deprecated
                  static String legacy;
              }
              """,
            """
              import jakarta.validation.constraints.NotNull;

              class Settings {
                  static String region;

                  private static Settings defaults;

                  @NotNull
                  private String name;

                  @Deprecated
                  static String legacy;
              }
              """
          )
        );
    }
}
