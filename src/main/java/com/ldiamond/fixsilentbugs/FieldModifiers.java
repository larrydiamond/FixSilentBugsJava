package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Tree;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Helpers for field declarations: adding a modifier while keeping the surrounding formatting intact, and naming fields.
 */
final class FieldModifiers {

    /*
     * The order the Java Language Specification recommends, and that javac, IDEs and checkstyle expect.
     */
    private static final List<J.Modifier.Type> CANONICAL_ORDER = Arrays.asList(
            J.Modifier.Type.Public, J.Modifier.Type.Protected, J.Modifier.Type.Private, J.Modifier.Type.Abstract,
            J.Modifier.Type.Static, J.Modifier.Type.Final, J.Modifier.Type.Transient, J.Modifier.Type.Volatile,
            J.Modifier.Type.Synchronized, J.Modifier.Type.Native, J.Modifier.Type.Strictfp);

    private FieldModifiers() {
    }

    /**
     * Adds a modifier in its conventional place, so {@code private final} becomes {@code private static final}.
     */
    static J.VariableDeclarations add(J.VariableDeclarations field, J.Modifier.Type type) {
        if (field.hasModifier(type)) {
            return field;
        }
        List<J.Modifier> modifiers = new ArrayList<>(field.getModifiers());
        int index = 0;
        while (index < modifiers.size() && rank(modifiers.get(index).getType()) < rank(type)) {
            index++;
        }

        Space prefix = Space.SINGLE_SPACE;
        if (index == 0) {
            if (modifiers.isEmpty()) {
                TypeTree typeExpression = field.getTypeExpression();
                if (typeExpression != null) {
                    prefix = typeExpression.getPrefix();
                    field = field.withTypeExpression(typeExpression.withPrefix(Space.SINGLE_SPACE));
                }
            } else {
                prefix = modifiers.get(0).getPrefix();
                modifiers.set(0, modifiers.get(0).withPrefix(Space.SINGLE_SPACE));
            }
        }
        modifiers.add(index, new J.Modifier(Tree.randomId(), prefix, Markers.EMPTY, type.name().toLowerCase(), type, Collections.emptyList()));
        return field.withModifiers(modifiers);
    }

    /**
     * Whether the field carries any annotation, on the declaration or on one of its modifiers.
     */
    static boolean hasAnnotations(J.VariableDeclarations field) {
        if (!field.getLeadingAnnotations().isEmpty()) {
            return true;
        }
        for (J.Modifier modifier : field.getModifiers()) {
            if (!modifier.getAnnotations().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The field an expression reads, such as {@code cache} or {@code this.cache}, or null if it is not a field.
     */
    static JavaType.@Nullable Variable fieldOf(@Nullable Expression expression) {
        JavaType.Variable variable = null;
        if (expression instanceof J.Identifier identifier) {
            variable = identifier.getFieldType();
        } else if (expression instanceof J.FieldAccess fieldAccess) {
            variable = fieldAccess.getName().getFieldType();
        }
        if (variable != null && variable.getOwner() instanceof JavaType.FullyQualified) {
            return variable;
        }
        return null;
    }

    /**
     * A key naming a field uniquely within the sources: its declaring type and its name.
     */
    static @Nullable String key(JavaType.@Nullable Variable variable) {
        if (variable == null) {
            return null;
        }
        JavaType.FullyQualified owner = TypeUtils.asFullyQualified(variable.getOwner());
        return owner == null ? null : owner.getFullyQualifiedName() + "#" + variable.getName();
    }

    private static int rank(J.Modifier.Type type) {
        int rank = CANONICAL_ORDER.indexOf(type);
        return rank < 0 ? CANONICAL_ORDER.size() : rank;
    }
}
