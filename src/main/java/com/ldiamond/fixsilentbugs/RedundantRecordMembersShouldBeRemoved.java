package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.marker.CompactConstructor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A record already has a canonical constructor that assigns each component, and an accessor that returns it. Writing them
 * out by hand adds code to read and keep in step with the components, and hides the ones that really do something.
 */
public class RedundantRecordMembersShouldBeRemoved extends Recipe {

    @Override
    public String getDisplayName() {
        return "Redundant record constructors and accessors should be removed";
    }

    @Override
    public String getDescription() {
        return "Removes record members that only repeat what the compiler generates: an empty compact constructor, a canonical " +
               "constructor that only assigns each component, and a public accessor that only returns its component. " +
               "Members with comments or annotations other than `@Override` are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6207");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (cd.getKind() != J.ClassDeclaration.Kind.Type.Record || cd.getPrimaryConstructor() == null) {
                    return cd;
                }
                List<J.VariableDeclarations> components = new ArrayList<>();
                for (Statement component : cd.getPrimaryConstructor()) {
                    if (!(component instanceof J.VariableDeclarations declaration)) {
                        return cd;
                    }
                    components.add(declaration);
                }
                return cd.withBody(cd.getBody().withStatements(Objects.requireNonNull(ListUtils.map(cd.getBody().getStatements(), statement ->
                        statement instanceof J.MethodDeclaration method && isRedundant(method, components) ? null : statement))));
            }
        };
    }

    private static boolean isRedundant(J.MethodDeclaration method, List<J.VariableDeclarations> components) {
        if (!method.getPrefix().getComments().isEmpty() || hasAnnotationOtherThanOverride(method) || method.getBody() == null) {
            return false;
        }
        if (method.getMarkers().findFirst(CompactConstructor.class).isPresent()) {
            return method.getBody().getStatements().isEmpty() && method.getBody().getEnd().getComments().isEmpty();
        }
        if (method.isConstructor()) {
            return isCanonicalAssigningEachComponent(method, components);
        }
        return isAccessor(method, components);
    }

    private static boolean isCanonicalAssigningEachComponent(J.MethodDeclaration constructor, List<J.VariableDeclarations> components) {
        List<Statement> parameters = constructor.getParameters();
        if (parameters.size() != components.size() || constructor.getBody().getStatements().size() != components.size()) {
            return false;
        }
        Set<String> names = new HashSet<>();
        for (int i = 0; i < components.size(); i++) {
            if (!(parameters.get(i) instanceof J.VariableDeclarations parameter) || !parameter.getLeadingAnnotations().isEmpty() ||
                !TypeUtils.isOfType(parameter.getType(), components.get(i).getType()) ||
                !parameter.getVariables().get(0).getSimpleName().equals(components.get(i).getVariables().get(0).getSimpleName())) {
                return false;
            }
            names.add(parameter.getVariables().get(0).getSimpleName());
        }
        Set<String> assigned = new HashSet<>();
        for (Statement statement : constructor.getBody().getStatements()) {
            if (!(statement instanceof J.Assignment assignment) || !(assignment.getVariable() instanceof J.FieldAccess field) ||
                !(field.getTarget() instanceof J.Identifier target) || !"this".equals(target.getSimpleName()) ||
                !(assignment.getAssignment() instanceof J.Identifier value) ||
                !value.getSimpleName().equals(field.getSimpleName()) || !assigned.add(field.getSimpleName())) {
                return false;
            }
        }
        return assigned.equals(names);
    }

    private static boolean isAccessor(J.MethodDeclaration method, List<J.VariableDeclarations> components) {
        if (!method.hasModifier(J.Modifier.Type.Public) || !method.getParameters().stream().allMatch(J.Empty.class::isInstance) ||
            method.getBody().getStatements().size() != 1 ||
            !(method.getBody().getStatements().get(0) instanceof J.Return aReturn) || method.getReturnTypeExpression() == null) {
            return false;
        }
        for (J.VariableDeclarations component : components) {
            String name = component.getVariables().get(0).getSimpleName();
            if (name.equals(method.getSimpleName()) && returnsField(aReturn.getExpression(), name) &&
                TypeUtils.isOfType(method.getReturnTypeExpression().getType(), component.getType())) {
                return true;
            }
        }
        return false;
    }

    private static boolean returnsField(Expression expression, String name) {
        if (expression instanceof J.Identifier identifier) {
            return identifier.getSimpleName().equals(name);
        }
        return expression instanceof J.FieldAccess field && field.getSimpleName().equals(name) &&
               field.getTarget() instanceof J.Identifier target && "this".equals(target.getSimpleName());
    }

    private static boolean hasAnnotationOtherThanOverride(J.MethodDeclaration method) {
        List<J.Annotation> annotations = new ArrayList<>(method.getLeadingAnnotations());
        for (J.Modifier modifier : method.getModifiers()) {
            annotations.addAll(modifier.getAnnotations());
        }
        for (J.Annotation annotation : annotations) {
            if (!TypeUtils.isOfClassType(annotation.getType(), "java.lang.Override")) {
                return true;
            }
        }
        return false;
    }
}
