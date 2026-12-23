package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.Iterator;

/**
 * Helpers that find what a tree sits inside.
 */
final class Enclosing {

    private Enclosing() {
    }

    /**
     * The method whose body directly holds the cursor's tree, or {@code null} when the tree is outside any method, or a
     * lambda, anonymous class or local class comes in between: a {@code return} there returns from that, not from the method.
     */
    static J.@Nullable MethodDeclaration method(Cursor cursor) {
        Iterator<Object> path = cursor.getPath();
        while (path.hasNext()) {
            Object value = path.next();
            if (value instanceof J.MethodDeclaration method) {
                return method;
            }
            if (value instanceof J.Lambda || value instanceof J.ClassDeclaration || value instanceof J.NewClass) {
                return null;
            }
        }
        return null;
    }

    /**
     * Whether the method has the given name, returns {@code returnType} and takes exactly {@code parameterCount} parameters.
     */
    static boolean isMethod(J.MethodDeclaration method, String name, JavaType.Primitive returnType, int parameterCount) {
        if (!name.equals(method.getSimpleName()) || method.getReturnTypeExpression() == null ||
            method.getReturnTypeExpression().getType() != returnType) {
            return false;
        }
        int parameters = 0;
        for (Object parameter : method.getParameters()) {
            if (parameter instanceof J.VariableDeclarations) {
                parameters++;
            }
        }
        return parameters == parameterCount;
    }
}
