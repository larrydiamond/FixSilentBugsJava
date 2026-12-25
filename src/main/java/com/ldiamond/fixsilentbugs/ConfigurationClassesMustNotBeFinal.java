package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Spring subclasses every {@code @Configuration} class with CGLIB, so that calling one {@code @Bean} method from another
 * returns the shared bean instead of a new object. A {@code final} class cannot be subclassed, and the application
 * fails to start.
 */
public class ConfigurationClassesMustNotBeFinal extends Recipe {

    private static final List<String> CONFIGURATIONS = Arrays.asList(
            "org.springframework.context.annotation.Configuration",
            "org.springframework.boot.SpringBootConfiguration",
            "org.springframework.boot.autoconfigure.SpringBootApplication");

    @Override
    public String getDisplayName() {
        return "`@Configuration` classes should not be `final`";
    }

    @Override
    public String getDescription() {
        return "Removes `final` from `@Configuration`, `@SpringBootConfiguration` and `@SpringBootApplication` classes, which " +
               "Spring must subclass to proxy their `@Bean` methods. Classes with `proxyBeanMethods = false` are left alone, " +
               "since Spring does not subclass them.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9021");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (!cd.hasModifier(J.Modifier.Type.Final) || !ClassModifiers.hasAnyAnnotation(cd, CONFIGURATIONS)) {
                    return cd;
                }
                for (J.Annotation annotation : ClassModifiers.annotations(cd)) {
                    if (Boolean.FALSE.equals(ClassModifiers.booleanAttribute(annotation, "proxyBeanMethods"))) {
                        return cd;
                    }
                }
                return ClassModifiers.remove(cd, J.Modifier.Type.Final);
            }
        };
    }
}
