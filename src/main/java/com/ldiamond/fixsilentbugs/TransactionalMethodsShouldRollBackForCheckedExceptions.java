package com.ldiamond.fixsilentbugs;

import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JContainer;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.NameTree;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * By default Spring rolls a transaction back only for unchecked exceptions. When a {@code @Transactional} method throws a
 * checked exception, the transaction commits whatever was written before the failure, and the caller sees an exception
 * for work that was in fact saved.
 */
public class TransactionalMethodsShouldRollBackForCheckedExceptions extends Recipe {

    private static final String TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional";

    private static final List<String> ROLLBACK_ATTRIBUTES = Arrays.asList(
            "rollbackFor", "rollbackForClassName", "noRollbackFor", "noRollbackForClassName");

    // A minimal source so the template can attribute the annotation without Spring on the recipe's classpath
    private static final String STUB =
            """
            package org.springframework.transaction.annotation;
            import java.lang.annotation.*;
            @Target({ElementType.TYPE, ElementType.METHOD})
            @Retention(RetentionPolicy.RUNTIME)
            public @interface Transactional {
                String value() default "";
                Class<? extends Throwable>[] rollbackFor() default {};
            }
            """;

    @Override
    public String getDisplayName() {
        return "`@Transactional` methods that throw checked exceptions should roll back for them";
    }

    @Override
    public String getDescription() {
        return "Adds `rollbackFor = Exception.class` to Spring's `@Transactional` on a method that declares a checked exception, " +
               "or on a class with such a method, so that the exception rolls the transaction back instead of committing it. " +
               "Annotations that already set `rollbackFor`, `rollbackForClassName`, `noRollbackFor` or `noRollbackForClassName` " +
               "are left alone. This changes behaviour: code that relied on a checked exception committing the transaction needs " +
               "`noRollbackFor` instead.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S8989");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Annotation visitAnnotation(J.Annotation annotation, ExecutionContext ctx) {
                J.Annotation a = super.visitAnnotation(annotation, ctx);
                if (!TypeUtils.isOfClassType(a.getType(), TRANSACTIONAL) || setsRollback(a) || !needsRollback(getCursor())) {
                    return a;
                }
                return withRollbackForException(a, getCursor());
            }
        };
    }

    /*
     * The annotated method declares a checked exception, or the annotated class has a method that does and has no
     * @Transactional of its own.
     */
    private static boolean needsRollback(Cursor annotationCursor) {
        Object annotated = annotationCursor.getParentTreeCursor().getValue();
        if (annotated instanceof J.MethodDeclaration method) {
            return declaresCheckedException(method);
        }
        if (annotated instanceof J.ClassDeclaration classDecl) {
            for (Statement statement : classDecl.getBody().getStatements()) {
                if (statement instanceof J.MethodDeclaration method && !method.hasModifier(J.Modifier.Type.Private) &&
                    !MethodModifiers.hasAnyAnnotation(method, Collections.singleton(TRANSACTIONAL)) &&
                    declaresCheckedException(method)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean declaresCheckedException(J.MethodDeclaration method) {
        if (method.getThrows() == null) {
            return false;
        }
        for (NameTree thrown : method.getThrows()) {
            if (TypeUtils.isAssignableTo("java.lang.Throwable", thrown.getType()) &&
                !TypeUtils.isAssignableTo("java.lang.RuntimeException", thrown.getType()) &&
                !TypeUtils.isAssignableTo("java.lang.Error", thrown.getType())) {
                return true;
            }
        }
        return false;
    }

    private static boolean setsRollback(J.Annotation annotation) {
        if (annotation.getArguments() == null) {
            return false;
        }
        for (Expression argument : annotation.getArguments()) {
            if (argument instanceof J.Assignment assignment && assignment.getVariable() instanceof J.Identifier variable &&
                ROLLBACK_ATTRIBUTES.contains(variable.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    /*
     * Parses @Transactional(value = "", rollbackFor = Exception.class) once to get correctly typed attributes, then adds them
     * to the annotation as written, so its other attributes and its formatting stay as they are. A lone unnamed value, as in
     * @Transactional("orders"), is spelled out as value = "orders", because Java allows the shorthand only on its own.
     */
    private static J.Annotation withRollbackForException(J.Annotation annotation, Cursor cursor) {
        J.Annotation parsed = JavaTemplate.builder("@Transactional(value = \"\", rollbackFor = Exception.class)")
                .imports(TRANSACTIONAL)
                .javaParser(JavaParser.fromJavaVersion().dependsOn(STUB))
                .build()
                .apply(cursor, annotation.getCoordinates().replace());
        J.Assignment value = (J.Assignment) parsed.getArguments().get(0);
        J.Assignment rollbackFor = (J.Assignment) parsed.getArguments().get(1);

        List<Expression> existing = annotation.getArguments() == null ? Collections.emptyList() : annotation.getArguments();
        List<JRightPadded<Expression>> arguments = new ArrayList<>();
        if (annotation.getArguments() != null) {
            arguments.addAll(annotation.getPadding().getArguments().getPadding().getElements());
        }
        arguments.removeIf(argument -> argument.getElement() instanceof J.Empty);
        if (arguments.size() == 1 && !(arguments.get(0).getElement() instanceof J.Assignment)) {
            Expression shorthand = arguments.get(0).getElement();
            arguments.set(0, arguments.get(0).withElement(
                    value.withPrefix(shorthand.getPrefix()).withAssignment(shorthand.withPrefix(Space.SINGLE_SPACE))));
        }
        Space before = arguments.isEmpty() ? Space.EMPTY : Space.SINGLE_SPACE;
        arguments.add(JRightPadded.build((Expression) rollbackFor.withPrefix(before)));
        Space containerPrefix = annotation.getArguments() == null || existing.isEmpty() ? Space.EMPTY
                : annotation.getPadding().getArguments().getBefore();
        return annotation.getPadding().withArguments(JContainer.build(containerPrefix, arguments, Markers.EMPTY));
    }
}
