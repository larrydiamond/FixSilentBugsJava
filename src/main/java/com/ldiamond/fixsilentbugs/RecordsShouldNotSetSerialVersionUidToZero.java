package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * Serialization ignores {@code serialVersionUID} for records unless it is set: a record without one already uses 0L.
 * Declaring it as 0L adds a field that changes nothing.
 */
public class RecordsShouldNotSetSerialVersionUidToZero extends Recipe {

    @Override
    public String getDisplayName() {
        return "Records should not set `serialVersionUID` to `0L`";
    }

    @Override
    public String getDescription() {
        return "Removes `static final long serialVersionUID = 0L;` from records, whose serialization uses 0L when the field is " +
               "absent.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6219");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (cd.getKind() != J.ClassDeclaration.Kind.Type.Record) {
                    return cd;
                }
                return cd.withBody(cd.getBody().withStatements(Objects.requireNonNull(ListUtils.map(cd.getBody().getStatements(), statement ->
                        isZeroSerialVersionUid(statement) ? null : statement))));
            }
        };
    }

    private static boolean isZeroSerialVersionUid(Object statement) {
        return statement instanceof J.VariableDeclarations field && field.getVariables().size() == 1 &&
               field.hasModifier(J.Modifier.Type.Static) && field.hasModifier(J.Modifier.Type.Final) &&
               "serialVersionUID".equals(field.getVariables().get(0).getSimpleName()) &&
               field.getVariables().get(0).getInitializer() instanceof J.Literal literal &&
               literal.getValue() instanceof Number number && number.longValue() == 0L &&
               field.getPrefix().getComments().isEmpty();
    }
}
