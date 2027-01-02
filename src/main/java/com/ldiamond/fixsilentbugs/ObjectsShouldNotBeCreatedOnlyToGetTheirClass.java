package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JLeftPadded;
import org.openrewrite.java.tree.Space;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.Set;

import static org.openrewrite.Tree.randomId;

/**
 * {@code new ArrayList<String>().getClass()} builds an object, runs its constructor, and throws it away, all to find
 * out a class that is written right there in the code. {@code ArrayList.class} is the same {@code Class} object.
 */
public class ObjectsShouldNotBeCreatedOnlyToGetTheirClass extends Recipe {

    @Override
    public String getDisplayName() {
        return "Objects should not be created only to call `getClass()`";
    }

    @Override
    public String getDescription() {
        return "Replaces `new Foo(..).getClass()` with `Foo.class`. Anonymous classes, inner classes created through an " +
               "outer instance, and constructor arguments that do more than name a value or a literal are left alone, because " +
               "removing the call would also remove what they do.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2133");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!"getClass".equals(m.getSimpleName()) || !m.getArguments().stream().allMatch(J.Empty.class::isInstance) ||
                    m.getSelect() == null || !(Expressions.unwrap(m.getSelect()) instanceof J.NewClass created) ||
                    created.getBody() != null || created.getEnclosing() != null || created.getClazz() == null ||
                    !created.getArguments().stream().allMatch(argument -> argument instanceof J.Empty ||
                                                                          Expressions.isSideEffectFree(argument))) {
                    return m;
                }
                J clazz = created.getClazz();
                if (clazz instanceof J.ParameterizedType parameterized) {
                    clazz = parameterized.getClazz();
                }
                if (!(clazz instanceof Expression type)) {
                    return m;
                }
                return new J.FieldAccess(randomId(), m.getPrefix(), Markers.EMPTY, type.withPrefix(Space.EMPTY),
                        JLeftPadded.build(new J.Identifier(randomId(), Space.EMPTY, Markers.EMPTY, Collections.emptyList(),
                                "class", m.getType(), null)),
                        m.getType());
            }
        };
    }
}
