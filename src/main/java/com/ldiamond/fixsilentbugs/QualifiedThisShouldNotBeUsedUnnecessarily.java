package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.Iterator;
import java.util.Set;

/**
 * {@code Outer.this} is needed only inside an inner class, to reach the enclosing instance. Written in {@code Outer}'s
 * own code it means plain {@code this}, and suggests an inner class where there is none.
 */
public class QualifiedThisShouldNotBeUsedUnnecessarily extends Recipe {

    @Override
    public String getDisplayName() {
        return "Qualified `this` should not be used when the unqualified form is enough";
    }

    @Override
    public String getDescription() {
        return "Replaces `Outer.this` with `this` where `Outer` is the innermost enclosing class, outside any anonymous class.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S9434");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
                J.FieldAccess f = (J.FieldAccess) super.visitFieldAccess(fieldAccess, ctx);
                if (!"this".equals(f.getSimpleName()) || !(f.getTarget() instanceof J.Identifier)) {
                    return f;
                }
                Iterator<Object> path = getCursor().getPath();
                while (path.hasNext()) {
                    Object value = path.next();
                    if (value instanceof J.NewClass newClass && newClass.getBody() != null) {
                        return f;
                    }
                    if (value instanceof J.ClassDeclaration classDecl) {
                        return TypeUtils.isOfType(classDecl.getType(), f.getTarget().getType()) ?
                                f.getName().withPrefix(f.getPrefix()).withType(classDecl.getType()) : f;
                    }
                }
                return f;
            }
        };
    }
}
