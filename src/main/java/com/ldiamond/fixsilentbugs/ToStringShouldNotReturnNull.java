package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Set;

/**
 * Callers of {@code toString()} do not expect {@code null}: string concatenation turns it into the text "null", and
 * {@code value.toString().length()} and similar calls throw a {@code NullPointerException} far from the method at fault.
 */
public class ToStringShouldNotReturnNull extends Recipe {

    @Override
    public String getDisplayName() {
        return "`toString()` should not return `null`";
    }

    @Override
    public String getDescription() {
        return "Replaces `return null;` with `return \"\";` in `toString()` methods. Returns inside lambdas and anonymous classes " +
               "within the method are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2225");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Return visitReturn(J.Return aReturn, ExecutionContext ctx) {
                J.Return r = super.visitReturn(aReturn, ctx);
                if (!(r.getExpression() instanceof J.Literal literal) || literal.getType() != JavaType.Primitive.Null) {
                    return r;
                }
                J.MethodDeclaration method = Enclosing.method(getCursor());
                if (method == null || !isToString(method)) {
                    return r;
                }
                return r.withExpression(literal.withValue("").withValueSource("\"\"").withType(JavaType.Primitive.String));
            }
        };
    }

    private static boolean isToString(J.MethodDeclaration method) {
        return "toString".equals(method.getSimpleName()) && method.getReturnTypeExpression() != null &&
               TypeUtils.isString(method.getReturnTypeExpression().getType()) &&
               method.getParameters().stream().noneMatch(J.VariableDeclarations.class::isInstance) &&
               !method.hasModifier(J.Modifier.Type.Static);
    }
}
