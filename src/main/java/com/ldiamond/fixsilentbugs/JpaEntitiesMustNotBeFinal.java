package com.ldiamond.fixsilentbugs;

import org.openrewrite.Cursor;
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
 * Hibernate loads lazy associations through proxies that subclass the entity. A {@code final} entity cannot be proxied,
 * so every association to it is fetched eagerly. A {@code final} method cannot be overridden, so on a proxy it runs
 * without loading the entity and silently reads the proxy's empty fields.
 */
public class JpaEntitiesMustNotBeFinal extends Recipe {

    private static final List<String> ENTITIES = Arrays.asList("jakarta.persistence.Entity", "javax.persistence.Entity");

    @Override
    public String getDisplayName() {
        return "JPA entity classes and methods should not be `final`";
    }

    @Override
    public String getDescription() {
        return "Removes `final` from `@Entity` classes and from their instance methods that are not private, so that the JPA " +
               "provider can create the lazy-loading proxies that subclass them.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S8947");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (cd.hasModifier(J.Modifier.Type.Final) && ClassModifiers.hasAnyAnnotation(cd, ENTITIES)) {
                    return ClassModifiers.remove(cd, J.Modifier.Type.Final);
                }
                return cd;
            }

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (m.hasModifier(J.Modifier.Type.Final) && !m.hasModifier(J.Modifier.Type.Private) &&
                    !m.hasModifier(J.Modifier.Type.Static) && isInEntity(getCursor())) {
                    return MethodModifiers.remove(m, J.Modifier.Type.Final);
                }
                return m;
            }
        };
    }

    private static boolean isInEntity(Cursor cursor) {
        Object parent = cursor.getParentTreeCursor().getValue();
        return parent instanceof J.Block &&
               cursor.getParentTreeCursor().getParentTreeCursor().getValue() instanceof J.ClassDeclaration classDecl &&
               ClassModifiers.hasAnyAnnotation(classDecl, ENTITIES);
    }
}
