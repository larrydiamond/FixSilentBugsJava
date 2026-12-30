package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * An abstract class that implements an interface already inherits its abstract methods. Declaring one again, with the
 * same signature and nothing added, is a second copy to keep in step with the interface.
 */
public class RedundantAbstractMethodsShouldBeRemoved extends Recipe {

    @Override
    public String getDisplayName() {
        return "Abstract methods should not repeat an interface method";
    }

    @Override
    public String getDescription() {
        return "Removes an abstract method of an abstract class that redeclares a method of an interface it implements with the " +
               "same return type and thrown exceptions. Declarations with comments or annotations other than `@Override`, which " +
               "may document or constrain the method, are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3038");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (cd.getKind() != J.ClassDeclaration.Kind.Type.Class || !cd.hasModifier(J.Modifier.Type.Abstract)) {
                    return cd;
                }
                return cd.withBody(cd.getBody().withStatements(Objects.requireNonNull(ListUtils.map(cd.getBody().getStatements(), statement ->
                        statement instanceof J.MethodDeclaration method && repeatsInterfaceMethod(method) ? null : statement))));
            }
        };
    }

    private static boolean repeatsInterfaceMethod(J.MethodDeclaration method) {
        JavaType.Method type = method.getMethodType();
        if (type == null || !method.hasModifier(J.Modifier.Type.Abstract) || method.getBody() != null ||
            !method.getPrefix().getComments().isEmpty() || hasAnnotationOtherThanOverride(method)) {
            return false;
        }
        Optional<JavaType.Method> overridden = TypeUtils.findOverriddenMethod(type);
        if (overridden.isEmpty() || overridden.get().getDeclaringType().getKind() != JavaType.FullyQualified.Kind.Interface) {
            return false;
        }
        JavaType.Method inherited = overridden.get();
        return TypeUtils.isOfType(type.getReturnType(), inherited.getReturnType()) &&
               new HashSet<>(type.getThrownExceptions()).equals(new HashSet<>(inherited.getThrownExceptions()));
    }

    private static boolean hasAnnotationOtherThanOverride(J.MethodDeclaration method) {
        for (J.Annotation annotation : method.getLeadingAnnotations()) {
            if (!TypeUtils.isOfClassType(annotation.getType(), "java.lang.Override")) {
                return true;
            }
        }
        for (J.Modifier modifier : method.getModifiers()) {
            if (!modifier.getAnnotations().isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
