package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RemoveAnnotationVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Bean Validation checks the fields of an object, and a static field belongs to no object, so a constraint such as
 * {@code @NotNull} on one is never checked. It reads as a guarantee that does not hold.
 */
public class BeanValidationConstraintsShouldNotBeOnStaticFields extends Recipe {

    private static final List<String> CONSTRAINT_PACKAGES = Arrays.asList(
            "jakarta.validation.constraints.", "javax.validation.constraints.", "org.hibernate.validator.constraints.");
    private static final List<String> VALID = Arrays.asList("jakarta.validation.Valid", "javax.validation.Valid");

    @Override
    public String getDisplayName() {
        return "Bean Validation constraints should not be placed on static fields";
    }

    @Override
    public String getDescription() {
        return "Removes `@NotNull`, `@Size`, `@Valid` and the other Jakarta, javax and Hibernate Validator constraints from " +
               "static fields, which Bean Validation never checks.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S8954");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                J.VariableDeclarations field = super.visitVariableDeclarations(multiVariable, ctx);
                if (!field.hasModifier(J.Modifier.Type.Static)) {
                    return field;
                }
                for (J.Annotation annotation : field.getLeadingAnnotations()) {
                    if (annotation.getType() instanceof JavaType.FullyQualified type && isConstraint(type.getFullyQualifiedName())) {
                        field = (J.VariableDeclarations) new RemoveAnnotationVisitor(new AnnotationMatcher("@" + type.getFullyQualifiedName()))
                                .visitNonNull(field, ctx, getCursor().getParentOrThrow());
                        maybeRemoveImport(type.getFullyQualifiedName());
                    }
                }
                return field;
            }
        };
    }

    private static boolean isConstraint(String fullyQualifiedName) {
        if (VALID.contains(fullyQualifiedName)) {
            return true;
        }
        for (String constraintPackage : CONSTRAINT_PACKAGES) {
            if (fullyQualifiedName.startsWith(constraintPackage)) {
                return true;
            }
        }
        return false;
    }
}
