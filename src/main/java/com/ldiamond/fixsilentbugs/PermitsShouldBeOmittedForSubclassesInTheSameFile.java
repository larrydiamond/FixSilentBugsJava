package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeTree;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * When every permitted subclass of a sealed type is declared in the same file, Java works the {@code permits} list out by
 * itself. Writing it out means a second place to update whenever a subclass is added.
 */
public class PermitsShouldBeOmittedForSubclassesInTheSameFile extends Recipe {

    @Override
    public String getDisplayName() {
        return "`permits` should be omitted when the subclasses are in the same file";
    }

    @Override
    public String getDescription() {
        return "Removes the `permits` clause of a sealed class or interface when every type it lists is declared in the same " +
               "source file, where the compiler infers the same list.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6217");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                Set<String> declared = new HashSet<>();
                new JavaIsoVisitor<Set<String>>() {
                    @Override
                    public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, Set<String> names) {
                        if (classDecl.getType() != null) {
                            names.add(classDecl.getType().getFullyQualifiedName());
                        }
                        return super.visitClassDeclaration(classDecl, names);
                    }
                }.visit(cu, declared);
                getCursor().putMessage("declared", declared);
                return super.visitCompilationUnit(cu, ctx);
            }

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (cd.getPermits() == null || cd.getPermits().isEmpty()) {
                    return cd;
                }
                Set<String> declared = getCursor().getNearestMessage("declared");
                for (TypeTree permitted : cd.getPermits()) {
                    if (!(permitted.getType() instanceof JavaType.FullyQualified type) || declared == null ||
                        !declared.contains(type.getFullyQualifiedName())) {
                        return cd;
                    }
                }
                return cd.getPadding().withPermits(null);
            }
        };
    }
}
