package com.ldiamond.fixsilentbugs;

import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.RemoveAnnotationVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Fixes ArchitectureUnitTests rules {@code OPTIONAL_NOT_NULLABLE}, {@code OPTIONAL_NOT_NULLABLE_JAVAX},
 * {@code OPTIONAL_NOT_NULLABLE_JSPECIFY} and {@code OPTIONAL_NOT_NULLABLE_SPRING}.
 */
public class OptionalMethodsShouldNotReturnNull extends Recipe {

    private static final String OPTIONAL = "java.util.Optional";

    static final List<String> NULLABLE_ANNOTATIONS = Collections.unmodifiableList(Arrays.asList(
            "jakarta.annotation.Nullable",
            "javax.annotation.Nullable",
            "org.jspecify.annotations.Nullable",
            "org.springframework.lang.Nullable"));

    @Override
    public String getDisplayName() {
        return "Methods returning `Optional` should return `Optional.empty()`, not null";
    }

    @Override
    public String getDescription() {
        return "Callers of a method that returns `Optional` do not expect null, so a null return throws a `NullPointerException` " +
               "far from its cause. Replaces `return null` with `return Optional.empty()` in methods that return `Optional`, " +
               "and removes the `@Nullable` annotation (jakarta, javax, JSpecify or Spring) that advertised the null. " +
               "Fixes ArchitectureUnitTests rules `OPTIONAL_NOT_NULLABLE`, `OPTIONAL_NOT_NULLABLE_JAVAX`, " +
               "`OPTIONAL_NOT_NULLABLE_JSPECIFY` and `OPTIONAL_NOT_NULLABLE_SPRING`.";
    }

    @Override
    public Set<String> getTags() {
        return new java.util.LinkedHashSet<>(Arrays.asList(
                "OPTIONAL_NOT_NULLABLE", "OPTIONAL_NOT_NULLABLE_JAVAX", "OPTIONAL_NOT_NULLABLE_JSPECIFY", "OPTIONAL_NOT_NULLABLE_SPRING"));
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(OPTIONAL, false), new JavaIsoVisitor<ExecutionContext>() {
            private final JavaTemplate empty = JavaTemplate.builder("Optional.empty()")
                    .imports(OPTIONAL)
                    .build();

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                if (!returnsOptional(m)) {
                    return m;
                }
                for (String nullable : NULLABLE_ANNOTATIONS) {
                    J.MethodDeclaration before = m;
                    m = (J.MethodDeclaration) new RemoveAnnotationVisitor(new AnnotationMatcher("@" + nullable))
                            .visitNonNull(m, ctx, getCursor().getParentOrThrow());
                    if (m != before) {
                        maybeRemoveImport(nullable);
                    }
                }
                return m;
            }

            @Override
            public J.Return visitReturn(J.Return aReturn, ExecutionContext ctx) {
                J.Return r = super.visitReturn(aReturn, ctx);
                Expression expression = r.getExpression();
                if (!(expression instanceof J.Literal) || ((J.Literal) expression).getValue() != null
                    || ((J.Literal) expression).getType() != JavaType.Primitive.Null) {
                    return r;
                }
                // The return belongs to the nearest method or lambda: a null returned from a lambda is the lambda's business
                Object owner = getCursor().dropParentUntil(p -> p instanceof J.MethodDeclaration || p instanceof J.Lambda
                                                                 || p instanceof J.ClassDeclaration || p == Cursor.ROOT_VALUE).getValue();
                if (!(owner instanceof J.MethodDeclaration) || !returnsOptional((J.MethodDeclaration) owner)) {
                    return r;
                }
                maybeAddImport(OPTIONAL);
                return r.withExpression(empty.<J.MethodInvocation>apply(new Cursor(getCursor(), expression), expression.getCoordinates().replace()));
            }
        });
    }

    private static boolean returnsOptional(J.MethodDeclaration method) {
        JavaType.Method type = method.getMethodType();
        if (type != null) {
            return TypeUtils.isOfClassType(type.getReturnType(), OPTIONAL);
        }
        return method.getReturnTypeExpression() != null && TypeUtils.isOfClassType(method.getReturnTypeExpression().getType(), OPTIONAL);
    }
}
