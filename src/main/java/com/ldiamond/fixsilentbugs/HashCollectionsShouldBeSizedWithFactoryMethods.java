package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The {@code int} given to {@code new HashMap<>(n)} is the number of buckets, not the number of entries: with the default
 * load factor, a map sized for 1000 entries this way resizes after 768 of them. Java 19's {@code HashMap.newHashMap(1000)}
 * takes the number of entries, which is what the code almost always means.
 */
public class HashCollectionsShouldBeSizedWithFactoryMethods extends Recipe {

    private static final Map<String, String> FACTORIES = new LinkedHashMap<>();

    static {
        FACTORIES.put("java.util.HashMap", "newHashMap");
        FACTORIES.put("java.util.LinkedHashMap", "newLinkedHashMap");
        FACTORIES.put("java.util.WeakHashMap", "newWeakHashMap");
        FACTORIES.put("java.util.HashSet", "newHashSet");
        FACTORIES.put("java.util.LinkedHashSet", "newLinkedHashSet");
    }

    @Override
    public String getDisplayName() {
        return "Hash-based collections with a known size should be created with `newHashMap` and its siblings";
    }

    @Override
    public String getDescription() {
        return "Replaces `new HashMap<>(n)` with `HashMap.newHashMap(n)`, and the same for `LinkedHashMap`, `WeakHashMap`, " +
               "`HashSet` and `LinkedHashSet`, in code for Java 19 or later, so that `n` is the number of entries the " +
               "collection holds before it resizes rather than the number of buckets. Calls that also give a load factor are " +
               "left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6485");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesJavaVersion<>(19), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass n = (J.NewClass) super.visitNewClass(newClass, ctx);
                if (n.getBody() != null || n.getClazz() == null || n.getArguments().size() != 1 ||
                    n.getArguments().get(0).getType() != JavaType.Primitive.Int) {
                    return n;
                }
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(n.getType());
                String factory = type == null ? null : FACTORIES.get(type.getFullyQualifiedName());
                if (factory == null) {
                    return n;
                }
                String name = type.getClassName();
                String typeArguments = "";
                if (n.getClazz() instanceof J.ParameterizedType parameterized && parameterized.getTypeParameters() != null &&
                    parameterized.getTypeParameters().stream().noneMatch(J.Empty.class::isInstance)) {
                    typeArguments = parameterized.getTypeParameters().stream()
                            .map(parameter -> parameter.printTrimmed(getCursor()))
                            .collect(Collectors.joining(", ", "<", ">"));
                }
                maybeAddImport(type.getFullyQualifiedName());
                Expression size = n.getArguments().get(0);
                JavaTemplate.Builder template = JavaTemplate.builder(name + "." + typeArguments + factory + "(#{any(int)})")
                        .imports(type.getFullyQualifiedName());
                return (typeArguments.isEmpty() ? template : template.contextSensitive())
                        .build()
                        .apply(getCursor(), n.getCoordinates().replace(), size);
            }
        });
    }
}
