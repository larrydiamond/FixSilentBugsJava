package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Statement;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * An arrow case, {@code case A -> { ... }}, never falls through to the next case, so a {@code break} at the end of its
 * block does nothing. It is usually left over from converting a colon-style switch.
 */
public class ArrowCasesShouldNotEndWithBreak extends Recipe {

    @Override
    public String getDisplayName() {
        return "Arrow-style `switch` cases should not end with `break`";
    }

    @Override
    public String getDescription() {
        return "Removes an unlabeled `break;` that ends the block of an arrow-style `case`, which cannot fall through anyway.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6205");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Case visitCase(J.Case aCase, ExecutionContext ctx) {
                J.Case c = super.visitCase(aCase, ctx);
                if (c.getType() != J.Case.Type.Rule || !(c.getBody() instanceof J.Block block)) {
                    return c;
                }
                List<Statement> statements = block.getStatements();
                if (statements.isEmpty() || !(statements.get(statements.size() - 1) instanceof J.Break aBreak) ||
                    aBreak.getLabel() != null || !aBreak.getPrefix().getComments().isEmpty()) {
                    return c;
                }
                return c.withBody(block.withStatements(statements.subList(0, statements.size() - 1)));
            }
        };
    }
}
