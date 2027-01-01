package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.RemoveAnnotationVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Statement;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static java.util.Objects.requireNonNull;

/**
 * The contract of {@code equals(Object)} says that {@code x.equals(null)} returns {@code false}, so its parameter can be
 * null. A non-null annotation on it is wrong, and tools that trust the annotation may flag the null check the method
 * needs as dead code, or drop it.
 * <p>
 * Only annotations that document nullness are removed. Lombok's {@code @NonNull} adds a null check that throws, and
 * Bean Validation's {@code @NotNull} is enforced by a validator, so removing them would change what the code does at run
 * time; they are left alone.
 */
public class EqualsParametersShouldNotBeNonnull extends Recipe {

    private static final MethodMatcher EQUALS = new MethodMatcher("* equals(java.lang.Object)");

    private static final List<String> NON_NULL_ANNOTATIONS = List.of(
            "javax.annotation.Nonnull",
            "jakarta.annotation.Nonnull",
            "edu.umd.cs.findbugs.annotations.NonNull",
            "org.jetbrains.annotations.NotNull",
            "org.jspecify.annotations.NonNull",
            "org.springframework.lang.NonNull",
            "org.eclipse.jdt.annotation.NonNull",
            "org.checkerframework.checker.nullness.qual.NonNull",
            "androidx.annotation.NonNull",
            "android.support.annotation.NonNull",
            "io.micrometer.common.lang.NonNull",
            "reactor.util.annotation.NonNull");

    @Override
    public String getDisplayName() {
        return "`equals` parameters should not be annotated as non-null";
    }

    @Override
    public String getDescription() {
        return "Removes non-null annotations such as `@Nonnull`, `@NonNull` and `@NotNull` from the parameter of " +
               "`equals(Object)`, which must accept null and return `false` for it. Lombok's `@NonNull` and Bean " +
               "Validation's `@NotNull` are left alone because they are checked at run time.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S4454");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);
                if (!EQUALS.matches(md.getMethodType())) {
                    return md;
                }
                return md.withParameters(requireNonNull(ListUtils.map(md.getParameters(), parameter -> withoutNonNull(parameter, ctx))));
            }

            private Statement withoutNonNull(Statement parameter, ExecutionContext ctx) {
                if (!(parameter instanceof J.VariableDeclarations)) {
                    return parameter;
                }
                J result = parameter;
                for (String annotation : NON_NULL_ANNOTATIONS) {
                    J removed = new RemoveAnnotationVisitor(new AnnotationMatcher("@" + annotation))
                            .visitNonNull(result, ctx, getCursor());
                    if (removed != result) {
                        maybeRemoveImport(annotation);
                        result = removed;
                    }
                }
                return result == parameter ? parameter : withoutEmptyAnnotatedType((J.VariableDeclarations) result);
            }

            /*
             * A type-use annotation written after a modifier, as in final @NonNull Object, leaves an annotated type
             * with no annotations behind, which prints an extra space: the plain type takes its place.
             */
            private J.VariableDeclarations withoutEmptyAnnotatedType(J.VariableDeclarations parameter) {
                if (parameter.getTypeExpression() instanceof J.AnnotatedType annotated && annotated.getAnnotations().isEmpty()) {
                    return parameter.withTypeExpression(annotated.getTypeExpression().withPrefix(annotated.getPrefix()));
                }
                return parameter;
            }
        };
    }
}
