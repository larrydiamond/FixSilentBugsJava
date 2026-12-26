package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In double-checked locking, the outer check reads the field without the lock. If the field is assigned first and the
 * object is set up afterwards ({@code instance = new Config(); instance.load();}), another thread can pass the outer
 * check and use the object before {@code load()} has run.
 */
public class DoubleCheckedLockingShouldAssignLast extends Recipe {

    @Override
    public String getDisplayName() {
        return "Double-checked locking should assign the field last";
    }

    @Override
    public String getDescription() {
        return "In double-checked locking, when the field is assigned and then used to finish setting the object up, builds the " +
               "object in a local variable and assigns the field as the last statement, so that no thread sees it half " +
               "initialized. Blocks that return, throw, break or continue after the assignment, or assign the field again, " +
               "are left alone.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S3064");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new AssignLast();
    }

    private static class AssignLast extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
            J.Block b = super.visitBlock(block, ctx);
            JavaType.Variable field = doubleCheckedField(getCursor());
            if (field == null) {
                return b;
            }
            List<Statement> statements = b.getStatements();
            int assigned = firstAssignment(statements, field);
            if (assigned < 0 || assigned == statements.size() - 1 ||
                !canMoveAssignment(statements.subList(assigned + 1, statements.size()), field)) {
                return b;
            }
            String typeText = declaredType(getCursor(), field);
            return typeText == null ? b : assignLast(b, assigned, field, typeText);
        }

        private J.Block assignLast(J.Block b, int assigned, JavaType.Variable field, String typeText) {
            J.Assignment assignment = (J.Assignment) b.getStatements().get(assigned);
            String local = field.getName() + "Local";
            Cursor blockCursor = new Cursor(getCursor().getParentOrThrow(), b);

            J.Block declared = JavaTemplate.builder(typeText + " " + local + " = #{any()};")
                    .contextSensitive()
                    .build()
                    .apply(blockCursor, assignment.getCoordinates().replace(), assignment.getAssignment());
            J.VariableDeclarations declaration = (J.VariableDeclarations) declared.getStatements().get(assigned);
            ReplaceFieldWithLocal replace = new ReplaceFieldWithLocal(field, declaration.getVariables().get(0).getName());

            List<Statement> statements = new ArrayList<>(declared.getStatements());
            for (int i = assigned + 1; i < statements.size(); i++) {
                statements.set(i, (Statement) replace.visitNonNull(statements.get(i), 0));
            }
            J.Block renamed = declared.withStatements(statements);
            return JavaTemplate.builder("#{any()} = " + local + ";")
                    .contextSensitive()
                    .build()
                    .apply(new Cursor(getCursor().getParentOrThrow(), renamed),
                            renamed.getCoordinates().lastStatement(), assignment.getVariable());
        }

        /*
         * The index of the first statement that assigns the field, or -1.
         */
        private static int firstAssignment(List<Statement> statements, JavaType.Variable field) {
            for (int i = 0; i < statements.size(); i++) {
                if (statements.get(i) instanceof J.Assignment assignment && isField(assignment.getVariable(), field)) {
                    return i;
                }
            }
            return -1;
        }

        /*
         * The field when the cursor is the body of the inner "if (field == null)" of a double-checked lock: an outer
         * "if (field == null)" whose only statement is a synchronized block holding this inner if.
         */
        private static JavaType.@Nullable Variable doubleCheckedField(Cursor blockCursor) {
            Cursor innerIf = blockCursor.getParentTreeCursor();
            if (!(innerIf.getValue() instanceof J.If inner) || inner.getThenPart() != blockCursor.getValue()) {
                return null;
            }
            JavaType.Variable field = nullCheckedField(inner.getIfCondition().getTree());
            Cursor syncBlock = innerIf.getParentTreeCursor();
            Cursor sync = syncBlock.getParentTreeCursor();
            if (field == null || !(sync.getValue() instanceof J.Synchronized)) {
                return null;
            }
            Cursor outerThen = sync.getParentTreeCursor();
            Cursor outer = outerThen.getValue() instanceof J.Block block && block.getStatements().size() == 1 ?
                    outerThen.getParentTreeCursor() : outerThen;
            if (outer.getValue() instanceof J.If outerIf && outerIf.getElsePart() == null) {
                JavaType.Variable outerField = nullCheckedField(outerIf.getIfCondition().getTree());
                if (outerField != null && outerField.equals(field)) {
                    return field;
                }
            }
            return null;
        }

        /*
         * The field's type as its declaration in an enclosing class writes it, so the local variable reads the same.
         */
        private static @Nullable String declaredType(Cursor cursor, JavaType.Variable field) {
            Iterator<Object> path = cursor.getPath();
            while (path.hasNext()) {
                if (path.next() instanceof J.ClassDeclaration classDecl) {
                    for (Statement statement : classDecl.getBody().getStatements()) {
                        if (statement instanceof J.VariableDeclarations declaration && declaration.getTypeExpression() != null &&
                            declaration.getVariables().stream().anyMatch(variable -> field.equals(variable.getVariableType()))) {
                            return declaration.getTypeExpression().printTrimmed(cursor);
                        }
                    }
                }
            }
            return null;
        }

        private static boolean canMoveAssignment(List<Statement> after, JavaType.Variable field) {
            AtomicBoolean safe = new AtomicBoolean(true);
            AtomicBoolean usesField = new AtomicBoolean(false);
            for (Statement statement : after) {
                new JavaIsoVisitor<Integer>() {
                    @Override
                    public J.Return visitReturn(J.Return aReturn, Integer p) {
                        safe.set(false);
                        return aReturn;
                    }

                    @Override
                    public J.Throw visitThrow(J.Throw thrown, Integer p) {
                        safe.set(false);
                        return thrown;
                    }

                    @Override
                    public J.Break visitBreak(J.Break breakStatement, Integer p) {
                        safe.set(false);
                        return breakStatement;
                    }

                    @Override
                    public J.Continue visitContinue(J.Continue continueStatement, Integer p) {
                        safe.set(false);
                        return continueStatement;
                    }

                    @Override
                    public J.Lambda visitLambda(J.Lambda lambda, Integer p) {
                        safe.set(false);
                        return lambda;
                    }

                    @Override
                    public J.Assignment visitAssignment(J.Assignment assignment, Integer p) {
                        if (isField(assignment.getVariable(), field)) {
                            safe.set(false);
                        }
                        return super.visitAssignment(assignment, p);
                    }

                    @Override
                    public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                        if (isField(identifier, field)) {
                            usesField.set(true);
                        }
                        return identifier;
                    }
                }.visit(statement, 0);
            }
            return safe.get() && usesField.get();
        }

        /*
         * The field compared with null in "field == null", "null == field" or "this.field == null".
         */
        private static JavaType.@Nullable Variable nullCheckedField(Expression condition) {
            if (condition instanceof J.Parentheses<?> parentheses && parentheses.getTree() instanceof Expression inside) {
                return nullCheckedField(inside);
            }
            if (!(condition instanceof J.Binary binary) || binary.getOperator() != J.Binary.Type.Equal) {
                return null;
            }
            if (binary.getRight() instanceof J.Literal right && right.getType() == JavaType.Primitive.Null) {
                return FieldModifiers.fieldOf(binary.getLeft());
            }
            if (binary.getLeft() instanceof J.Literal left && left.getType() == JavaType.Primitive.Null) {
                return FieldModifiers.fieldOf(binary.getRight());
            }
            return null;
        }
    }

    /*
     * Replaces each read of the field, "field" or "this.field", with the local variable.
     */
    private static class ReplaceFieldWithLocal extends JavaVisitor<Integer> {
        private final JavaType.Variable field;
        private final J.Identifier localName;

        ReplaceFieldWithLocal(JavaType.Variable field, J.Identifier localName) {
            this.field = field;
            this.localName = localName;
        }

        @Override
        public J visitIdentifier(J.Identifier identifier, Integer p) {
            if (isField(identifier, field) &&
                !(getCursor().getParentTreeCursor().getValue() instanceof J.FieldAccess fieldAccess &&
                  fieldAccess.getName() == identifier)) {
                return localName.withId(Tree.randomId()).withPrefix(identifier.getPrefix());
            }
            return identifier;
        }

        @Override
        public J visitFieldAccess(J.FieldAccess fieldAccess, Integer p) {
            if (isField(fieldAccess, field)) {
                return localName.withId(Tree.randomId()).withPrefix(fieldAccess.getPrefix());
            }
            return super.visitFieldAccess(fieldAccess, p);
        }
    }

    private static boolean isField(Expression expression, JavaType.Variable field) {
        return field.equals(FieldModifiers.fieldOf(expression));
    }
}
