package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;
import org.openrewrite.marker.SearchResult;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Fixes ArchitectureUnitTests rule {@code SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS}.
 * <p>
 * A call such as {@code this.save()} or {@code save()} from another method of the same bean never reaches the Spring proxy, so
 * {@code @Transactional}, {@code @Cacheable}, {@code @Async} or {@code @PreAuthorize} on {@code save()} silently does nothing.
 * The recipe gives the bean a lazily resolved reference to its own proxy and routes those calls through it:
 * <pre>{@code
 * private OrderService self;
 *
 * @Autowired
 * void setSelf(@Lazy OrderService self) {
 *     this.self = self;
 * }
 * }</pre>
 * Setter injection keeps the class clear of ArchUnit's field injection rule, and {@code @Lazy} avoids a circular reference
 * at startup. Calls from constructors, static methods, initializers and {@code @PostConstruct} or {@code @PreDestroy} methods are
 * left alone because the reference cannot be used safely there. Classes that are not recognisably Spring beans are only marked,
 * since a reference that is never injected would be null.
 */
public class SpringProxiedMethodsShouldNotBeCalledInsideSameClass extends Recipe {

    static final String NOT_A_BEAN_MESSAGE = "This call bypasses the Spring proxy, so the annotation on the called method has no effect. " +
                                             "The class is not annotated as a Spring bean, so a self reference could not be injected automatically.";

    private static final String AUTOWIRED = "org.springframework.beans.factory.annotation.Autowired";
    private static final String LAZY = "org.springframework.context.annotation.Lazy";
    private static final String COMPONENT = "org.springframework.stereotype.Component";

    private static final List<String> BEAN_ANNOTATIONS = Arrays.asList(
            COMPONENT,
            "org.springframework.stereotype.Service",
            "org.springframework.stereotype.Repository",
            "org.springframework.stereotype.Controller",
            "org.springframework.web.bind.annotation.RestController",
            "org.springframework.context.annotation.Configuration");

    private static final List<String> INJECTION_ANNOTATIONS = Arrays.asList(
            AUTOWIRED,
            "jakarta.inject.Inject",
            "javax.inject.Inject",
            "jakarta.annotation.Resource",
            "javax.annotation.Resource");

    private static final List<String> LIFECYCLE_ANNOTATIONS = Arrays.asList(
            "jakarta.annotation.PostConstruct",
            "javax.annotation.PostConstruct",
            "jakarta.annotation.PreDestroy",
            "javax.annotation.PreDestroy");

    // Minimal sources so templates can attribute the annotations without Spring on the recipe's classpath
    private static final String[] STUBS = {
            "package org.springframework.beans.factory.annotation;\n" +
            "import java.lang.annotation.*;\n" +
            "@Target({ElementType.CONSTRUCTOR, ElementType.METHOD, ElementType.PARAMETER, ElementType.FIELD, ElementType.ANNOTATION_TYPE})\n" +
            "@Retention(RetentionPolicy.RUNTIME)\n" +
            "public @interface Autowired { boolean required() default true; }",
            "package org.springframework.context.annotation;\n" +
            "import java.lang.annotation.*;\n" +
            "@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.PARAMETER, ElementType.FIELD})\n" +
            "@Retention(RetentionPolicy.RUNTIME)\n" +
            "public @interface Lazy { boolean value() default true; }"
    };

    @Override
    public String getDisplayName() {
        return "Call Spring-proxied methods through the bean's proxy";
    }

    @Override
    public String getDescription() {
        return "Calling a method annotated with `@Transactional`, `@Cacheable`, `@CachePut`, `@CacheEvict`, `@Caching`, `@Async`, " +
               "`@PreAuthorize`, `@PostAuthorize` or `@Secured` from another method of the same class bypasses the Spring proxy, so the " +
               "annotation silently has no effect. Adds a lazily injected reference to the bean's own proxy (setter injection with " +
               "`@Lazy`) and routes those calls through it. Classes that are not annotated as Spring beans are only marked. " +
               "Fixes ArchitectureUnitTests rule `SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("SPRING_PROXIED_METHODS_SHOULD_NOT_BE_CALLED_INSIDE_SAME_CLASS");
    }

    @Override
    @SuppressWarnings("unchecked")
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        TreeVisitor<?, ExecutionContext>[] usesAny = SpringProxiedAnnotations.SELF_INVOCATION.stream()
                .map(type -> new UsesType<ExecutionContext>(type, false))
                .toArray(TreeVisitor[]::new);
        return Preconditions.check(Preconditions.or(usesAny), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                // Nested classes are fixed on their own, and first
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                JavaType.FullyQualified classType = cd.getType();
                if (classType == null || cd.getKind() != J.ClassDeclaration.Kind.Type.Class) {
                    return cd;
                }

                AtomicBoolean hasSelfCalls = new AtomicBoolean();
                new SelfCallVisitor(classType, Mode.FIND, null, null, hasSelfCalls).visit(cd, ctx, getCursor().getParentOrThrow());
                if (!hasSelfCalls.get()) {
                    return cd;
                }

                if (!isSpringBean(cd)) {
                    return (J.ClassDeclaration) new SelfCallVisitor(classType, Mode.MARK, null, null, hasSelfCalls)
                            .visitNonNull(cd, ctx, getCursor().getParentOrThrow());
                }

                String selfName = findInjectedSelfField(cd, classType);
                if (selfName == null) {
                    selfName = uniqueName(cd);
                    cd = addSelfReference(cd, selfName, ctx);
                }
                JavaType.Variable selfType = fieldType(cd, selfName);
                return (J.ClassDeclaration) new SelfCallVisitor(classType, Mode.REWRITE, selfName, selfType, hasSelfCalls)
                        .visitNonNull(cd, ctx, getCursor().getParentOrThrow());
            }

            private J.ClassDeclaration addSelfReference(J.ClassDeclaration cd, String name, ExecutionContext ctx) {
                String typeText = cd.getSimpleName() + typeArguments(cd);
                String setter = "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
                JavaParser.Builder<?, ?> parser = JavaParser.fromJavaVersion().dependsOn(STUBS);

                // Each template goes in as the first statement, so add the setter first and the field above it
                cd = JavaTemplate.builder("@Autowired\nvoid " + setter + "(@Lazy " + typeText + " " + name + ") {\n" +
                                          "    this." + name + " = " + name + ";\n}")
                        .contextSensitive()
                        .javaParser(parser)
                        .imports(AUTOWIRED, LAZY)
                        .build()
                        .apply(updateCursor(cd), cd.getBody().getCoordinates().firstStatement());
                cd = JavaTemplate.builder("private " + typeText + " " + name + ";")
                        .contextSensitive()
                        .javaParser(parser)
                        .build()
                        .apply(updateCursor(cd), cd.getBody().getCoordinates().firstStatement());
                maybeAddImport(AUTOWIRED);
                maybeAddImport(LAZY);
                return separateWithBlankLines(cd);
            }

            /*
             * Field directly under the class header, then a blank line, the setter, a blank line and whatever came first before.
             */
            private J.ClassDeclaration separateWithBlankLines(J.ClassDeclaration cd) {
                List<Statement> statements = new ArrayList<>(cd.getBody().getStatements());
                String whitespace = statements.get(0).getPrefix().getWhitespace();
                String indent = whitespace.substring(whitespace.lastIndexOf('\n') + 1);
                statements.set(0, statements.get(0).withPrefix(Space.format("\n" + indent)));
                statements.set(1, statements.get(1).withPrefix(Space.format("\n\n" + indent)));
                if (statements.size() > 2) {
                    Space next = statements.get(2).getPrefix();
                    if (!next.getWhitespace().contains("\n\n")) {
                        statements.set(2, statements.get(2).withPrefix(next.withWhitespace("\n" + next.getWhitespace())));
                    }
                }
                return cd.withBody(cd.getBody().withStatements(statements));
            }
        });
    }

    private enum Mode {
        /** Only report through {@code found} whether there is any call that bypasses the proxy. */
        FIND,
        /** Mark each call that bypasses the proxy for review. */
        MARK,
        /** Route each call that bypasses the proxy through the self reference. */
        REWRITE
    }

    private static class SelfCallVisitor extends JavaIsoVisitor<ExecutionContext> {
        private final JavaType.FullyQualified classType;
        private final Mode mode;
        private final @Nullable String selfName;
        private final JavaType.@Nullable Variable selfType;
        private final AtomicBoolean found;

        SelfCallVisitor(JavaType.FullyQualified classType, Mode mode, @Nullable String selfName, JavaType.@Nullable Variable selfType,
                        AtomicBoolean found) {
            this.classType = classType;
            this.mode = mode;
            this.selfName = selfName;
            this.selfType = selfType;
            this.found = found;
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
            if (!isSelfCall(mi)) {
                return mi;
            }
            found.set(true);
            if (mode == Mode.MARK) {
                return SearchResult.found(mi, NOT_A_BEAN_MESSAGE);
            }
            if (mode == Mode.FIND || selfName == null) {
                return mi;
            }
            Space prefix = mi.getSelect() == null ? Space.EMPTY : mi.getSelect().getPrefix();
            return mi.withSelect(new J.Identifier(Tree.randomId(), prefix, Markers.EMPTY, Collections.emptyList(),
                    selfName, classType, selfType));
        }

        private boolean isSelfCall(J.MethodInvocation mi) {
            JavaType.Method target = mi.getMethodType();
            if (target == null || target.hasFlags(Flag.Static)
                || !TypeUtils.isOfClassType(target.getDeclaringType(), classType.getFullyQualifiedName())) {
                return false;
            }
            if (mi.getSelect() != null
                && !(mi.getSelect() instanceof J.Identifier && "this".equals(((J.Identifier) mi.getSelect()).getSimpleName()))) {
                return false;
            }
            if (!hasAnnotation(target.getAnnotations(), SpringProxiedAnnotations.SELF_INVOCATION)) {
                return false;
            }
            // Only from instance methods of this class: anonymous and nested classes, constructors and lifecycle callbacks are excluded
            J.MethodDeclaration caller = getCursor().firstEnclosing(J.MethodDeclaration.class);
            if (caller == null || caller.getMethodType() == null || caller.isConstructor()
                || caller.hasModifier(J.Modifier.Type.Static)
                || !TypeUtils.isOfClassType(caller.getMethodType().getDeclaringType(), classType.getFullyQualifiedName())
                || MethodModifiers.hasAnyAnnotation(caller, LIFECYCLE_ANNOTATIONS)) {
                return false;
            }
            return true;
        }
    }

    private static boolean hasAnnotation(List<JavaType.FullyQualified> annotations, List<String> wanted) {
        for (JavaType.FullyQualified annotation : annotations) {
            for (String type : wanted) {
                if (TypeUtils.isOfClassType(annotation, type)) {
                    return true;
                }
            }
        }
        return false;
    }

    /*
     * A class annotated with a Spring stereotype, directly or through a meta-annotation such as @RestController.
     */
    private static boolean isSpringBean(J.ClassDeclaration cd) {
        for (J.Annotation annotation : cd.getLeadingAnnotations()) {
            if (isBeanAnnotation(TypeUtils.asFullyQualified(annotation.getType()), new HashSet<>())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBeanAnnotation(JavaType.@Nullable FullyQualified annotation, Set<String> seen) {
        if (annotation == null || !seen.add(annotation.getFullyQualifiedName())) {
            return false;
        }
        if (BEAN_ANNOTATIONS.contains(annotation.getFullyQualifiedName())) {
            return true;
        }
        for (JavaType.FullyQualified meta : annotation.getAnnotations()) {
            if (isBeanAnnotation(meta, seen)) {
                return true;
            }
        }
        return false;
    }

    /*
     * An instance field of the class's own type that is already field injected, so it holds the proxy.
     */
    private static @Nullable String findInjectedSelfField(J.ClassDeclaration cd, JavaType.FullyQualified classType) {
        for (Statement statement : cd.getBody().getStatements()) {
            if (!(statement instanceof J.VariableDeclarations)) {
                continue;
            }
            J.VariableDeclarations field = (J.VariableDeclarations) statement;
            if (field.hasModifier(J.Modifier.Type.Static) || field.getVariables().size() != 1
                || !TypeUtils.isOfClassType(field.getType(), classType.getFullyQualifiedName())) {
                continue;
            }
            for (J.Annotation annotation : field.getLeadingAnnotations()) {
                for (String injection : INJECTION_ANNOTATIONS) {
                    if (TypeUtils.isOfClassType(annotation.getType(), injection)) {
                        return field.getVariables().get(0).getSimpleName();
                    }
                }
            }
        }
        return null;
    }

    private static JavaType.@Nullable Variable fieldType(J.ClassDeclaration cd, String name) {
        for (Statement statement : cd.getBody().getStatements()) {
            if (statement instanceof J.VariableDeclarations) {
                for (J.VariableDeclarations.NamedVariable variable : ((J.VariableDeclarations) statement).getVariables()) {
                    if (variable.getSimpleName().equals(name)) {
                        return variable.getVariableType();
                    }
                }
            }
        }
        return null;
    }

    /*
     * "self", unless that name or its setter is already used anywhere in the class, where a local could shadow the new field.
     */
    private static String uniqueName(J.ClassDeclaration cd) {
        Set<String> used = new JavaIsoVisitor<Set<String>>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Set<String> names) {
                names.add(identifier.getSimpleName());
                return identifier;
            }
        }.reduce(cd, new HashSet<>());
        String name = "self";
        for (int i = 2; used.contains(name) || used.contains("set" + Character.toUpperCase(name.charAt(0)) + name.substring(1)); i++) {
            name = "self" + i;
        }
        return name;
    }

    private static String typeArguments(J.ClassDeclaration cd) {
        List<J.TypeParameter> typeParameters = cd.getTypeParameters();
        if (typeParameters == null || typeParameters.isEmpty()) {
            return "";
        }
        return typeParameters.stream()
                .map(tp -> tp.getName() instanceof J.Identifier ? ((J.Identifier) tp.getName()).getSimpleName() : tp.getName().toString().trim())
                .collect(Collectors.joining(", ", "<", ">"));
    }
}
