package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * {@code Integer.valueOf(text).intValue()} and {@code int n = new Integer(text)} parse the string into an {@code int},
 * box it in an {@code Integer}, and unbox it straight away. {@code Integer.parseInt(text)} says what the code does and
 * skips the object.
 */
public class StringsShouldBeParsedIntoPrimitives extends Recipe {

    @Override
    public String getDisplayName() {
        return "Strings should be parsed into primitives with `parseInt` and its siblings";
    }

    @Override
    public String getDescription() {
        return "Replaces `Integer.valueOf(text).intValue()`, `new Integer(text).intValue()`, and `Integer.valueOf(text)` or " +
               "`new Integer(text)` assigned, initialized or returned as an `int`, with `Integer.parseInt(text)`, and the same " +
               "for `Long`, `Short`, `Byte`, `Double`, `Float` and `Boolean`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S2130");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                Boxing.Wrapper unboxed = Boxing.unboxing(m.getSimpleName());
                if (unboxed != null && m.getSelect() != null && m.getArguments().stream().allMatch(J.Empty.class::isInstance) &&
                    unboxed == Boxing.boxedWrapper(m.getSelect())) {
                    J parsed = parse(m.getSelect(), unboxed, getCursor(), m);
                    if (parsed != null) {
                        return parsed;
                    }
                }
                return parseWhereUnboxed(m, getCursor());
            }

            @Override
            public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                return parseWhereUnboxed((J.NewClass) super.visitNewClass(newClass, ctx), getCursor());
            }
        };
    }

    /*
     * The parse call for a valueOf or constructor call whose value goes straight into a variable, field or return value of
     * the wrapper's primitive type, or the call itself.
     */
    private static J parseWhereUnboxed(Expression boxing, Cursor cursor) {
        Boxing.Wrapper wrapper = Boxing.boxedWrapper(boxing);
        if (wrapper == null || wrapper.primitive() != targetType(boxing, cursor)) {
            return boxing;
        }
        J parsed = parse(boxing, wrapper, cursor, boxing);
        return parsed == null ? boxing : parsed;
    }

    private static JavaType.@Nullable Primitive targetType(Expression expression, Cursor cursor) {
        Object parent = cursor.getParentTreeCursor().getValue();
        JavaType target = null;
        if (parent instanceof J.VariableDeclarations.NamedVariable variable && variable.getInitializer() == expression &&
            variable.getVariableType() != null) {
            target = variable.getVariableType().getType();
        } else if (parent instanceof J.Assignment assignment && assignment.getAssignment() == expression) {
            target = assignment.getVariable().getType();
        } else if (parent instanceof J.Return) {
            J.MethodDeclaration method = Enclosing.method(cursor.getParentTreeCursor());
            target = method == null || method.getMethodType() == null ? null : method.getMethodType().getReturnType();
        }
        return Expressions.primitive(target);
    }

    /*
     * The parse call that replaces the tree at the cursor, when the boxing call takes a string, and a radix for the
     * integer types; otherwise null.
     */
    private static @Nullable J parse(Expression boxing, Boxing.Wrapper wrapper, Cursor cursor, Expression replaced) {
        List<Expression> arguments = Boxing.boxedArguments(boxing);
        if (arguments == null || wrapper.parseMethod() == null || arguments.isEmpty() ||
            !TypeUtils.isOfClassType(arguments.get(0).getType(), "java.lang.String")) {
            return null;
        }
        String call = wrapper.simpleName() + "." + wrapper.parseMethod();
        if (arguments.size() == 2) {
            return JavaTemplate.builder(call + "(#{any(java.lang.String)}, #{any(int)})")
                    .build()
                    .apply(cursor, replaced.getCoordinates().replace(), arguments.get(0), arguments.get(1));
        }
        return JavaTemplate.builder(call + "(#{any(java.lang.String)})")
                .build()
                .apply(cursor, replaced.getCoordinates().replace(), arguments.get(0));
    }
}
