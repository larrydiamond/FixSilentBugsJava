package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * In a declaration, {@code int[] sizes = new int[]{1, 2};} repeats the type the declaration already gives, where
 * {@code int[] sizes = {1, 2};} is the same array.
 */
public class ArrayInitializersShouldUseShorthand extends Recipe {

    @Override
    public String getDisplayName() {
        return "Array initializers in declarations should use the shorthand form";
    }

    @Override
    public String getDescription() {
        return "Replaces `new T[]{...}` with `{...}` when it initializes a field or local variable declared with the same array " +
               "type. Declarations using `var`, and arrays of a different type than the declaration, such as " +
               "`Object[] values = new String[]{...}`, are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9439");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                J.VariableDeclarations declarations = super.visitVariableDeclarations(multiVariable, ctx);
                if (declarations.getTypeExpression() == null ||
                    declarations.getTypeExpression() instanceof J.Identifier identifier && "var".equals(identifier.getSimpleName())) {
                    return declarations;
                }
                return declarations.withVariables(Objects.requireNonNull(ListUtils.map(declarations.getVariables(), variable -> {
                    if (variable.getInitializer() instanceof J.NewArray newArray && newArray.getTypeExpression() != null &&
                        newArray.getInitializer() != null && newArray.getDimensions().stream()
                                .allMatch(dimension -> dimension.getIndex() instanceof J.Empty) &&
                        variable.getVariableType() != null &&
                        TypeUtils.isOfType(variable.getVariableType().getType(), newArray.getType())) {
                        J.NewArray shorthand = newArray.withTypeExpression(null).withDimensions(Collections.emptyList());
                        shorthand = shorthand.getPadding().withInitializer(
                                shorthand.getPadding().getInitializer().withBefore(Space.EMPTY));
                        return variable.withInitializer(shorthand);
                    }
                    return variable;
                })));
            }
        };
    }
}
