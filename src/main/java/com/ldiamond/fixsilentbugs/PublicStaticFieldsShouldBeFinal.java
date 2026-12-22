package com.ldiamond.fixsilentbugs;

import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

import java.util.HashSet;
import java.util.Set;

/**
 * Reimplements the second half of the transtator rule {@code PrivateFinalStaticToo}.
 * <p>
 * A {@code public static} field that is not {@code final} is a global variable any code can overwrite, from any thread, with
 * no way to see who did it. When nothing in the sources assigns it after its initializer, making it {@code final} removes that
 * risk without changing behavior.
 */
public class PublicStaticFieldsShouldBeFinal extends ScanningRecipe<Set<String>> {

    @Override
    public String getDisplayName() {
        return "`public static` fields should be `final`";
    }

    @Override
    public String getDescription() {
        return "Adds `final` to `public static` fields that have an initializer and that no source file in the repository assigns. " +
               "Annotated and `volatile` fields are left alone. Code outside the repository, such as the users of a published library, " +
               "can no longer assign the field. Reimplements the transtator rule `PrivateFinalStaticToo`.";
    }

    @Override
    public Set<String> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    /*
     * First pass, over every source file: collect the fields that are assigned anywhere.
     */
    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<String> assigned) {
        return new JavaIsoVisitor<>() {
            @Override
            public J.Assignment visitAssignment(J.Assignment assignment, ExecutionContext ctx) {
                record(assignment.getVariable());
                return super.visitAssignment(assignment, ctx);
            }

            @Override
            public J.AssignmentOperation visitAssignmentOperation(J.AssignmentOperation assignOp, ExecutionContext ctx) {
                record(assignOp.getVariable());
                return super.visitAssignmentOperation(assignOp, ctx);
            }

            @Override
            public J.Unary visitUnary(J.Unary unary, ExecutionContext ctx) {
                if (unary.getOperator().isModifying()) {
                    record(unary.getExpression());
                }
                return super.visitUnary(unary, ctx);
            }

            private void record(Expression target) {
                String key = FieldModifiers.key(FieldModifiers.fieldOf(target));
                if (key != null) {
                    assigned.add(key);
                }
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<String> assigned) {
        return new JavaIsoVisitor<>() {
            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                J.VariableDeclarations field = super.visitVariableDeclarations(multiVariable, ctx);
                if (field.hasModifier(J.Modifier.Type.Public) && field.hasModifier(J.Modifier.Type.Static) &&
                    !field.hasModifier(J.Modifier.Type.Final) && !field.hasModifier(J.Modifier.Type.Volatile) &&
                    !FieldModifiers.hasAnnotations(field) && isClassField(getCursor()) && neverReassigned(field, assigned)) {
                    return FieldModifiers.add(field, J.Modifier.Type.Final);
                }
                return field;
            }
        };
    }

    private static boolean neverReassigned(J.VariableDeclarations field, Set<String> assigned) {
        for (J.VariableDeclarations.NamedVariable variable : field.getVariables()) {
            String key = FieldModifiers.key(variable.getVariableType());
            if (variable.getInitializer() == null || key == null || assigned.contains(key)) {
                return false;
            }
        }
        return true;
    }

    /*
     * Interface fields are already implicitly final, so only fields declared directly in a class or enum body qualify.
     */
    private static boolean isClassField(Cursor cursor) {
        Cursor parent = cursor.getParentTreeCursor();
        return parent.getValue() instanceof J.Block &&
               parent.getParentTreeCursor().getValue() instanceof J.ClassDeclaration classDecl &&
               (classDecl.getKind() == J.ClassDeclaration.Kind.Type.Class || classDecl.getKind() == J.ClassDeclaration.Kind.Type.Enum);
    }
}
