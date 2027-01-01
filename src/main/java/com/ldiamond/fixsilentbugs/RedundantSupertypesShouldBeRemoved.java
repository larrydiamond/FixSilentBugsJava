package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JContainer;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Every class extends {@code Object}, and a class already implements every interface of its superclass and of the
 * interfaces it lists. Naming them again makes the type hierarchy look wider than it is.
 */
public class RedundantSupertypesShouldBeRemoved extends Recipe {

    @Override
    public String getDisplayName() {
        return "Redundant `extends` and `implements` should be removed";
    }

    @Override
    public String getDescription() {
        return "Removes `extends Object`, and removes an interface from `implements` (or from an interface's `extends`) when the " +
               "superclass or another listed interface already has it. `Class.getInterfaces()` then no longer lists the removed " +
               "interface directly, which only matters to code that reflects on the declared interfaces.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S1939");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                TypeTree superclass = cd.getExtends();
                if (superclass != null && TypeUtils.isOfClassType(superclass.getType(), "java.lang.Object")) {
                    cd = cd.getPadding().withExtends(null);
                    superclass = null;
                }
                JContainer<TypeTree> interfaces = cd.getPadding().getImplements();
                if (interfaces == null) {
                    return cd;
                }
                List<JRightPadded<TypeTree>> elements = interfaces.getPadding().getElements();
                List<JRightPadded<TypeTree>> kept = new ArrayList<>();
                for (int i = 0; i < elements.size(); i++) {
                    if (!isInheritedElsewhere(elements, i, superclass)) {
                        kept.add(elements.get(i));
                    }
                }
                if (kept.size() == elements.size()) {
                    return cd;
                }
                if (kept.isEmpty()) {
                    return cd.getPadding().withImplements(null);
                }
                if (kept.get(0) != elements.get(0)) {
                    kept.set(0, kept.get(0).withElement(kept.get(0).getElement().withPrefix(elements.get(0).getElement().getPrefix())));
                }
                JRightPadded<TypeTree> last = kept.get(kept.size() - 1);
                kept.set(kept.size() - 1, last.withAfter(elements.get(elements.size() - 1).getAfter()));
                return cd.getPadding().withImplements(interfaces.getPadding().withElements(kept));
            }
        };
    }

    private static boolean isInheritedElsewhere(List<JRightPadded<TypeTree>> elements, int index, @Nullable TypeTree superclass) {
        JavaType type = elements.get(index).getElement().getType();
        if (!(type instanceof JavaType.FullyQualified)) {
            return false;
        }
        if (superclass != null && superclass.getType() != null && TypeUtils.isAssignableTo(type, superclass.getType())) {
            return true;
        }
        for (int i = 0; i < elements.size(); i++) {
            JavaType other = elements.get(i).getElement().getType();
            if (i != index && other != null && !TypeUtils.isOfType(other, type) && TypeUtils.isAssignableTo(type, other)) {
                return true;
            }
        }
        return false;
    }
}
