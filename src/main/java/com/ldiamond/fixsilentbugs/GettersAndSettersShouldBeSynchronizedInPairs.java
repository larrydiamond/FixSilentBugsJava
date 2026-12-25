package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A {@code synchronized} setter whose getter is not synchronized (or the other way round) gives no visibility guarantee:
 * without the lock on both sides, a thread calling the getter can keep reading a stale value long after another thread
 * set a new one.
 */
public class GettersAndSettersShouldBeSynchronizedInPairs extends Recipe {

    @Override
    public String getDisplayName() {
        return "Getters and setters should be synchronized in pairs";
    }

    @Override
    public String getDescription() {
        return "When a class has a simple getter (`return field;`) and setter (`this.field = value;`) for the same field and only " +
               "one of them is `synchronized`, makes the other `synchronized` too, so that both use the same lock.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2886");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                Map<String, Boolean> getters = new HashMap<>();
                Map<String, Boolean> setters = new HashMap<>();
                for (Statement statement : cd.getBody().getStatements()) {
                    if (statement instanceof J.MethodDeclaration method && !method.hasModifier(J.Modifier.Type.Static)) {
                        String got = gotField(method);
                        if (got != null) {
                            getters.put(got, method.hasModifier(J.Modifier.Type.Synchronized));
                        }
                        String set = setField(method);
                        if (set != null) {
                            setters.put(set, method.hasModifier(J.Modifier.Type.Synchronized));
                        }
                    }
                }
                Set<String> unpaired = new HashSet<>();
                for (Map.Entry<String, Boolean> getter : getters.entrySet()) {
                    Boolean setter = setters.get(getter.getKey());
                    if (setter != null && !setter.equals(getter.getValue())) {
                        unpaired.add(getter.getKey());
                    }
                }
                if (unpaired.isEmpty()) {
                    return cd;
                }
                return cd.withBody(cd.getBody().withStatements(Objects.requireNonNull(ListUtils.map(cd.getBody().getStatements(), statement -> {
                    if (statement instanceof J.MethodDeclaration method && !method.hasModifier(J.Modifier.Type.Static) &&
                        (unpaired.contains(gotField(method)) || unpaired.contains(setField(method)))) {
                        return MethodModifiers.add(method, J.Modifier.Type.Synchronized);
                    }
                    return statement;
                }))));
            }
        };
    }

    /*
     * The field a method named getX or isX returns with its only statement, "return x;" or "return this.x;".
     */
    private static @Nullable String gotField(J.MethodDeclaration method) {
        String name = method.getSimpleName();
        if (!(name.startsWith("get") && name.length() > 3 || name.startsWith("is") && name.length() > 2) ||
            !method.getParameters().stream().allMatch(J.Empty.class::isInstance) || method.getBody() == null ||
            method.getBody().getStatements().size() != 1 ||
            !(method.getBody().getStatements().get(0) instanceof J.Return aReturn)) {
            return null;
        }
        return fieldName(aReturn.getExpression());
    }

    /*
     * The field a method named setX with one parameter assigns that parameter to with its only statement.
     */
    private static @Nullable String setField(J.MethodDeclaration method) {
        if (!method.getSimpleName().startsWith("set") || method.getSimpleName().length() <= 3 ||
            method.getParameters().size() != 1 || !(method.getParameters().get(0) instanceof J.VariableDeclarations parameter) ||
            method.getBody() == null || method.getBody().getStatements().size() != 1 ||
            !(method.getBody().getStatements().get(0) instanceof J.Assignment assignment) ||
            !(assignment.getAssignment() instanceof J.Identifier value) ||
            !value.getSimpleName().equals(parameter.getVariables().get(0).getSimpleName())) {
            return null;
        }
        return fieldName(assignment.getVariable());
    }

    private static @Nullable String fieldName(@Nullable Expression expression) {
        JavaType.Variable field = FieldModifiers.fieldOf(expression);
        return field == null || !(field.getOwner() instanceof JavaType.FullyQualified) ? null : field.getName();
    }
}
