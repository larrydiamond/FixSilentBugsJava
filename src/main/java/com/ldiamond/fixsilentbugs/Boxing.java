package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.Arrays;
import java.util.List;

/**
 * The primitive wrapper classes, and how to recognize a value being boxed into one and unboxed again.
 */
final class Boxing {

    /**
     * A primitive type, its wrapper class, the method that unboxes it, and the method that parses a string into it.
     */
    record Wrapper(JavaType.Primitive primitive, String className, String unboxMethod, @Nullable String parseMethod) {

        String simpleName() {
            return className.substring(className.lastIndexOf('.') + 1);
        }

        String keyword() {
            return primitive.getKeyword();
        }
    }

    static final List<Wrapper> WRAPPERS = Arrays.asList(
            new Wrapper(JavaType.Primitive.Int, "java.lang.Integer", "intValue", "parseInt"),
            new Wrapper(JavaType.Primitive.Long, "java.lang.Long", "longValue", "parseLong"),
            new Wrapper(JavaType.Primitive.Short, "java.lang.Short", "shortValue", "parseShort"),
            new Wrapper(JavaType.Primitive.Byte, "java.lang.Byte", "byteValue", "parseByte"),
            new Wrapper(JavaType.Primitive.Double, "java.lang.Double", "doubleValue", "parseDouble"),
            new Wrapper(JavaType.Primitive.Float, "java.lang.Float", "floatValue", "parseFloat"),
            new Wrapper(JavaType.Primitive.Boolean, "java.lang.Boolean", "booleanValue", "parseBoolean"),
            new Wrapper(JavaType.Primitive.Char, "java.lang.Character", "charValue", null));

    private Boxing() {
    }

    static @Nullable Wrapper wrapperOf(@Nullable JavaType type) {
        for (Wrapper wrapper : WRAPPERS) {
            if (TypeUtils.isOfClassType(type, wrapper.className())) {
                return wrapper;
            }
        }
        return null;
    }

    static @Nullable Wrapper wrapperFor(JavaType.@Nullable Primitive primitive) {
        for (Wrapper wrapper : WRAPPERS) {
            if (wrapper.primitive() == primitive) {
                return wrapper;
            }
        }
        return null;
    }

    static @Nullable Wrapper unboxing(String methodName) {
        for (Wrapper wrapper : WRAPPERS) {
            if (wrapper.unboxMethod().equals(methodName)) {
                return wrapper;
            }
        }
        return null;
    }

    /**
     * For {@code Integer.valueOf(x)} or {@code new Integer(x)}, and the same for the other wrappers: the arguments.
     * Otherwise {@code null}.
     */
    static @Nullable List<Expression> boxedArguments(Expression expression) {
        Expression e = Expressions.unwrap(expression);
        if (e instanceof J.MethodInvocation valueOf && "valueOf".equals(valueOf.getSimpleName()) &&
            valueOf.getMethodType() != null && valueOf.getMethodType().hasFlags(Flag.Static) &&
            wrapperOf(valueOf.getMethodType().getDeclaringType()) != null) {
            return valueOf.getArguments();
        }
        if (e instanceof J.NewClass boxing && boxing.getBody() == null && wrapperOf(boxing.getType()) != null) {
            return boxing.getArguments();
        }
        return null;
    }

    /**
     * The wrapper a {@code valueOf} or constructor call creates.
     */
    static @Nullable Wrapper boxedWrapper(Expression expression) {
        Expression e = Expressions.unwrap(expression);
        if (e instanceof J.MethodInvocation valueOf && valueOf.getMethodType() != null) {
            return wrapperOf(valueOf.getMethodType().getDeclaringType());
        }
        return e instanceof J.NewClass boxing ? wrapperOf(boxing.getType()) : null;
    }
}
