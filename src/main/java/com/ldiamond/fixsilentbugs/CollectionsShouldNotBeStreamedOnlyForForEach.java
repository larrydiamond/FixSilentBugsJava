package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Set;

/**
 * {@code names.stream().forEach(action)} builds a stream pipeline to do what {@code names.forEach(action)} does on the
 * collection itself, which also runs the action in the collection's iteration order.
 */
public class CollectionsShouldNotBeStreamedOnlyForForEach extends Recipe {

    private static final MethodMatcher FOR_EACH = new MethodMatcher("java.util.stream.Stream forEach(java.util.function.Consumer)");
    private static final MethodMatcher STREAM = new MethodMatcher("java.util.Collection stream()", true);

    @Override
    public String getDescription() {
        return "Replaces `collection.stream().forEach(action)` with `collection.forEach(action)`. `parallelStream()` and " +
               "streams with other operations before `forEach` are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3706");
    }

    @Override
    public String getDisplayName() {
        return "Collections should not be streamed only to call `forEach`";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!FOR_EACH.matches(m) || !(m.getSelect() instanceof J.MethodInvocation stream) || !STREAM.matches(stream) ||
                    stream.getSelect() == null) {
                    return m;
                }
                return JavaTemplate.builder("#{any(java.util.Collection)}.forEach(#{any(java.util.function.Consumer)})")
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), stream.getSelect(), m.getArguments().get(0));
            }
        };
    }
}
