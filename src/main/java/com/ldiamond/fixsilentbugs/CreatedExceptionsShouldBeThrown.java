package com.ldiamond.fixsilentbugs;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

import static org.openrewrite.Tree.randomId;

/**
 * {@code new IllegalArgumentException("negative amount");} on its own line builds an exception and drops it: the
 * {@code throw} is missing, so the check that was meant to stop bad input lets it through.
 */
public class CreatedExceptionsShouldBeThrown extends Recipe {

    @Override
    public String getDisplayName() {
        return "Exceptions should not be created without being thrown";
    }

    @Override
    public String getDescription() {
        return "Adds the missing `throw` to a statement that only creates a `RuntimeException` or `Error`, such as " +
               "`new IllegalStateException(\"closed\");`, when it is the last statement of its block or the body of an " +
               "`if` or `else`. Checked exceptions are left alone, since throwing one would need a `throws` clause, and so " +
               "are statements followed by others, which a `throw` would make unreachable.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3984");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
                J.Block b = super.visitBlock(block, ctx);
                return b.withStatements(Objects.requireNonNull(ListUtils.mapLast(b.getStatements(), CreatedExceptionsShouldBeThrown::thrown)));
            }

            @Override
            public J.If visitIf(J.If iff, ExecutionContext ctx) {
                J.If i = super.visitIf(iff, ctx);
                return i.withThenPart(thrown(i.getThenPart()));
            }

            @Override
            public J.If.Else visitElse(J.If.Else anElse, ExecutionContext ctx) {
                J.If.Else e = super.visitElse(anElse, ctx);
                return e.withBody(thrown(e.getBody()));
            }
        };
    }

    private static Statement thrown(Statement statement) {
        if (statement instanceof J.NewClass newClass && newClass.getBody() == null && isUnchecked(newClass)) {
            return new J.Throw(randomId(), newClass.getPrefix(), Markers.EMPTY, newClass.withPrefix(Space.SINGLE_SPACE));
        }
        return statement;
    }

    private static boolean isUnchecked(J.NewClass newClass) {
        return TypeUtils.isAssignableTo("java.lang.RuntimeException", newClass.getType()) ||
               TypeUtils.isAssignableTo("java.lang.Error", newClass.getType());
    }
}
