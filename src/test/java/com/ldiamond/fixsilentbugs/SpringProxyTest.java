package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.tree.J;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.openrewrite.java.Assertions.java;

class SpringProxyTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion().classpath("spring-context", "spring-tx", "spring-beans", "spring-core"));
    }

    @DocumentExample
    @Test
    void makesAsyncMethodsPublic() {
        rewriteRun(
          spec -> spec.recipe(new AsyncMethodsMustBePublic()),
          java(
            """
              import org.springframework.scheduling.annotation.Async;

              class Mailer {
                  @Async
                  void packagePrivate() {
                  }

                  @Async
                  protected void isProtected() {
                  }

                  @Async
                  private final void privateFinal() {
                  }

                  @Async
                  public void alreadyPublic() {
                  }

                  void notAsync() {
                  }
              }
              """,
            """
              import org.springframework.scheduling.annotation.Async;

              class Mailer {
                  @Async
                  public void packagePrivate() {
                  }

                  @Async
                  public void isProtected() {
                  }

                  @Async
                  public final void privateFinal() {
                  }

                  @Async
                  public void alreadyPublic() {
                  }

                  void notAsync() {
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void makesProxiedMethodsOverridable() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsMustNotBePrivateFinalOrStatic()),
          java(
            """
              import org.springframework.cache.annotation.Cacheable;
              import org.springframework.transaction.annotation.Transactional;

              class Orders {
                  @Transactional
                  private void privateTx() {
                  }

                  @Transactional
                  public final void finalTx() {
                  }

                  @Cacheable("orders") private final String privateFinalCached() {
                      return "";
                  }

                  @Transactional
                  protected void protectedTx() {
                  }

                  private final void notProxied() {
                  }
              }
              """,
            """
              import org.springframework.cache.annotation.Cacheable;
              import org.springframework.transaction.annotation.Transactional;

              class Orders {
                  @Transactional
                  public void privateTx() {
                  }

                  @Transactional
                  public void finalTx() {
                  }

                  @Cacheable("orders") public String privateFinalCached() {
                      return "";
                  }

                  @Transactional
                  protected void protectedTx() {
                  }

                  private final void notProxied() {
                  }
              }
              """
          )
        );
    }

    @Test
    void marksStaticProxiedMethods() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsMustNotBePrivateFinalOrStatic()),
          java(
            """
              import org.springframework.transaction.annotation.Transactional;

              class Orders {
                  @Transactional
                  public static void staticTx() {
                  }
              }
              """,
            """
              import org.springframework.transaction.annotation.Transactional;

              class Orders {
                  /*~~(Spring proxies cannot intercept static methods, so this annotation is ignored. Make the method an instance method by hand, then update its callers.)~~>*/@Transactional
                  public static void staticTx() {
                  }
              }
              """
          )
        );
    }

    @DocumentExample
    @Test
    void routesSelfCallsThroughTheProxy() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              public class OrderService {
                  private final String name = "orders";

                  public void placeAll(int count) {
                      for (int i = 0; i < count; i++) {
                          place(i);
                      }
                      this.place(-1);
                      Runnable later = () -> place(0);
                      later.run();
                  }

                  @Transactional
                  public void place(int id) {
                      audit();
                  }

                  void audit() {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              public class OrderService {
                  private OrderService self;

                  @Autowired
                  void setSelf(@Lazy OrderService self) {
                      this.self = self;
                  }

                  private final String name = "orders";

                  public void placeAll(int count) {
                      for (int i = 0; i < count; i++) {
                          self.place(i);
                      }
                      self.place(-1);
                      Runnable later = () -> self.place(0);
                      later.run();
                  }

                  @Transactional
                  public void place(int id) {
                      audit();
                  }

                  void audit() {
                  }
              }
              """
          )
        );
    }

    @Test
    void reusesAnInjectedSelfReferenceAndAvoidsNameClashes() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.cache.annotation.Cacheable;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.stereotype.Component;

              @Component
              class Prices {
                  @Autowired
                  @Lazy
                  private Prices me;

                  String quote(String sku) {
                      return me.lookup(sku) + lookup(sku);
                  }

                  @Cacheable("prices")
                  public String lookup(String sku) {
                      return sku;
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.cache.annotation.Cacheable;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.stereotype.Component;

              @Component
              class Prices {
                  @Autowired
                  @Lazy
                  private Prices me;

                  String quote(String sku) {
                      return me.lookup(sku) + me.lookup(sku);
                  }

                  @Cacheable("prices")
                  public String lookup(String sku) {
                      return sku;
                  }
              }
              """
          ),
          java(
            """
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Shipping {
                  void ship(String self) {
                      send(self);
                  }

                  @Transactional
                  public void send(String parcel) {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Shipping {
                  private Shipping self2;

                  @Autowired
                  void setSelf2(@Lazy Shipping self2) {
                      this.self2 = self2;
                  }

                  void ship(String self) {
                      self2.send(self);
                  }

                  @Transactional
                  public void send(String parcel) {
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesConstructorsStaticMethodsAndOtherClassesAlone() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Ledger {
                  Ledger() {
                      post();
                  }

                  static void helper(Ledger ledger) {
                      ledger.post();
                  }

                  void other(Ledger ledger) {
                      ledger.post();
                      new Object() {
                          void inner() {
                              post();
                          }
                      };
                  }

                  @Transactional
                  public void post() {
                  }
              }
              """
          )
        );
    }

    @Test
    void marksSelfCallsInClassesThatAreNotSpringBeans() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.transaction.annotation.Transactional;

              class Plain {
                  void run() {
                      save();
                  }

                  @Transactional
                  public void save() {
                  }
              }
              """,
            """
              import org.springframework.transaction.annotation.Transactional;

              class Plain {
                  void run() {
                      /*~~(This call bypasses the Spring proxy, so the annotation on the called method has no effect. The class is not annotated as a Spring bean, so a self reference could not be injected automatically.)~~>*/save();
                  }

                  @Transactional
                  public void save() {
                  }
              }
              """
          )
        );
    }

    @Test
    void recognisesMetaAnnotatedBeans() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass())
            .parser(JavaParser.fromJavaVersion().classpath("spring-context", "spring-tx", "spring-beans", "spring-core", "spring-web")),
          java(
            """
              import org.springframework.transaction.annotation.Transactional;
              import org.springframework.web.bind.annotation.RestController;

              @RestController
              class Api {
                  public void handle() {
                      work();
                  }

                  @Transactional
                  public void work() {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.transaction.annotation.Transactional;
              import org.springframework.web.bind.annotation.RestController;

              @RestController
              class Api {
                  private Api self;

                  @Autowired
                  void setSelf(@Lazy Api self) {
                      this.self = self;
                  }

                  public void handle() {
                      self.work();
                  }

                  @Transactional
                  public void work() {
                  }
              }
              """
          )
        );
    }

    @Test
    void compositeRecipeFixesTheWholeBean() {
        rewriteRun(
          spec -> spec.recipeFromResources("com.ldiamond.fixsilentbugs.FixSilentSpringProxyBugs"),
          java(
            """
              import org.springframework.scheduling.annotation.Async;
              import org.springframework.stereotype.Service;

              @Service
              class Notifier {
                  void broadcast(String message) {
                      send(message);
                  }

                  @Async
                  void send(String message) {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.scheduling.annotation.Async;
              import org.springframework.stereotype.Service;

              @Service
              class Notifier {
                  private Notifier self;

                  @Autowired
                  void setSelf(@Lazy Notifier self) {
                      this.self = self;
                  }

                  void broadcast(String message) {
                      self.send(message);
                  }

                  @Async
                  public void send(String message) {
                  }
              }
              """
          )
        );
    }

    @Test
    void describesTheSelfInvocationRecipe() {
        SpringProxiedMethodsShouldNotBeCalledInsideSameClass recipe = new SpringProxiedMethodsShouldNotBeCalledInsideSameClass();
        assertEquals("Call Spring-proxied methods through the bean's proxy", recipe.getDisplayName());
        assertEquals(Set.of("SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS"), recipe.getTags());
    }

    @Test
    void recognisesBeansThroughCustomStereotypes() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import java.lang.annotation.Retention;
              import java.lang.annotation.RetentionPolicy;
              import org.springframework.stereotype.Service;

              @Retention(RetentionPolicy.RUNTIME)
              @Service
              @interface UseCase {
              }
              """
          ),
          java(
            """
              import org.springframework.transaction.annotation.Transactional;

              @UseCase
              class Checkout {
                  void run() {
                      pay();
                  }

                  @Transactional
                  public void pay() {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.transaction.annotation.Transactional;

              @UseCase
              class Checkout {
                  private Checkout self;

                  @Autowired
                  void setSelf(@Lazy Checkout self) {
                      this.self = self;
                  }

                  void run() {
                      self.pay();
                  }

                  @Transactional
                  public void pay() {
                  }
              }
              """
          )
        );
    }

    @Test
    void onlyMarksClassesWhoseAnnotationsAreNotStereotypes() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.transaction.annotation.Transactional;

              @Deprecated
              class Legacy {
                  void run() {
                      save();
                  }

                  @Transactional
                  public void save() {
                  }
              }
              """,
            """
              import org.springframework.transaction.annotation.Transactional;

              @Deprecated
              class Legacy {
                  void run() {
                      /*~~(This call bypasses the Spring proxy, so the annotation on the called method has no effect. The class is not annotated as a Spring bean, so a self reference could not be injected automatically.)~~>*/save();
                  }

                  @Transactional
                  public void save() {
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsTheTypeParametersOfAGenericBean() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Store<K, V> {
                  void putAll(K key, V value) {
                      put(key, value);
                  }

                  @Transactional
                  public void put(K key, V value) {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Store<K, V> {
                  private Store<K, V> self;

                  @Autowired
                  void setSelf(@Lazy Store<K, V> self) {
                      this.self = self;
                  }

                  void putAll(K key, V value) {
                      self.put(key, value);
                  }

                  @Transactional
                  public void put(K key, V value) {
                  }
              }
              """,
            spec -> spec.afterRecipe(cu -> {
                List<J.Identifier> selects = new ArrayList<>();
                new JavaIsoVisitor<List<J.Identifier>>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, List<J.Identifier> found) {
                        if (method.getSelect() instanceof J.Identifier select && "self".equals(select.getSimpleName())) {
                            found.add(select);
                        }
                        return super.visitMethodInvocation(method, found);
                    }
                }.visit(cu, selects);
                assertFalse(selects.isEmpty());
                for (J.Identifier select : selects) {
                    assertEquals("self", select.getFieldType() == null ? null : select.getFieldType().getName(),
                            "the new select refers to the self field");
                }
            })
          )
        );
    }

    @Test
    void picksTheNextFreeNameWhenSeveralAreTaken() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Mailer {
                  void run(String self, String self2) {
                      send();
                  }

                  @Transactional
                  public void send() {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Mailer {
                  private Mailer self3;

                  @Autowired
                  void setSelf3(@Lazy Mailer self3) {
                      this.self3 = self3;
                  }

                  void run(String self, String self2) {
                      self3.send();
                  }

                  @Transactional
                  public void send() {
                  }
              }
              """
          )
        );
    }

    @Test
    void doesNotReuseASelfFieldThatIsNotInjected() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Billing {
                  @Deprecated
                  private Billing previous;

                  void run() {
                      charge();
                  }

                  @Transactional
                  public void charge() {
                  }
              }
              """,
            """
              import org.springframework.beans.factory.annotation.Autowired;
              import org.springframework.context.annotation.Lazy;
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Billing {
                  private Billing self;

                  @Autowired
                  void setSelf(@Lazy Billing self) {
                      this.self = self;
                  }

                  @Deprecated
                  private Billing previous;

                  void run() {
                      self.charge();
                  }

                  @Transactional
                  public void charge() {
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesCallsToMethodsWithoutProxiedAnnotationsAlone() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.stereotype.Service;
              import org.springframework.transaction.annotation.Transactional;

              @Service
              class Reports {
                  void run() {
                      old();
                  }

                  @Deprecated
                  public void old() {
                  }

                  @Transactional
                  public void unused() {
                  }
              }
              """
          )
        );
    }

    @Test
    void leavesInterfacesAlone() {
        rewriteRun(
          spec -> spec.recipe(new SpringProxiedMethodsShouldNotBeCalledInsideSameClass()),
          java(
            """
              import org.springframework.transaction.annotation.Transactional;

              interface Accounts {
                  default void run() {
                      save();
                  }

                  @Transactional
                  default void save() {
                  }
              }
              """
          )
        );
    }
}
