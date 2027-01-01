package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesJavaVersion;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.Statement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Since Java 14 one case can list several labels. {@code case "a": case "b": doSomething();} says "a or b" by falling
 * through an empty case, which reads like a forgotten statement; {@code case "a", "b": doSomething();} says it directly.
 * <p>
 * {@code default}, {@code null}, patterns, guarded cases and cases with a comment between them are left alone.
 */
public class SwitchCasesShouldUseCommaSeparatedLabels extends Recipe {

    @Override
    public String getDisplayName() {
        return "Switch cases that share statements should list their labels together";
    }

    @Override
    public String getDescription() {
        return "Merges an empty `case A:` that falls through to `case B:` into `case A, B:` in code for Java 14 or " +
               "later.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6208");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesJavaVersion<>(14), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.Switch visitSwitch(J.Switch switchStatement, ExecutionContext ctx) {
                J.Switch s = super.visitSwitch(switchStatement, ctx);
                return s.withCases(merged(s.getCases()));
            }

            @Override
            public J.SwitchExpression visitSwitchExpression(J.SwitchExpression switchExpression, ExecutionContext ctx) {
                J.SwitchExpression s = super.visitSwitchExpression(switchExpression, ctx);
                return s.withCases(merged(s.getCases()));
            }
        });
    }

    private static J.Block merged(J.Block cases) {
        List<Statement> statements = cases.getStatements();
        List<Statement> result = new ArrayList<>(statements.size());
        boolean changed = false;
        J.Case pending = null;
        for (int i = 0; i < statements.size(); i++) {
            Statement statement = statements.get(i);
            if (pending != null) {
                statement = withLabelsOf(pending, (J.Case) statement);
                pending = null;
                changed = true;
            }
            if (i + 1 < statements.size() && fallsThroughToMergeableCase(statement, statements.get(i + 1))) {
                pending = (J.Case) statement;
            } else {
                result.add(statement);
            }
        }
        return changed ? cases.withStatements(result) : cases;
    }

    private static boolean fallsThroughToMergeableCase(Statement statement, Statement next) {
        return statement instanceof J.Case current && current.getStatements().isEmpty() && hasOnlyConstantLabels(current) &&
               next instanceof J.Case following && hasOnlyConstantLabels(following) &&
               following.getPrefix().getComments().isEmpty();
    }

    private static boolean hasOnlyConstantLabels(J.Case c) {
        if (c.getType() != J.Case.Type.Statement || c.getGuard() != null || c.getCaseLabels().isEmpty()) {
            return false;
        }
        for (J label : c.getCaseLabels()) {
            boolean constant = label instanceof J.Literal literal && literal.getValue() != null ||
                               label instanceof J.Identifier identifier && !"default".equals(identifier.getSimpleName()) ||
                               label instanceof J.FieldAccess;
            if (!constant) {
                return false;
            }
        }
        return true;
    }

    /*
     * The following case, with the empty case's labels in front of its own and the empty case's place in the switch.
     */
    private static J.Case withLabelsOf(J.Case empty, J.Case following) {
        List<JRightPadded<J>> labels = new ArrayList<>(empty.getPadding().getCaseLabels().getPadding().getElements());
        labels.addAll(following.getPadding().getCaseLabels().getPadding().getElements());
        return following
                .withPrefix(empty.getPrefix())
                .getPadding()
                .withCaseLabels(following.getPadding().getCaseLabels().getPadding().withElements(labels));
    }
}
