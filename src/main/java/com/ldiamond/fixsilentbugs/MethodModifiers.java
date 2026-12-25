package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Tree;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Helpers that add, remove and change method modifiers while keeping the surrounding formatting intact.
 */
final class MethodModifiers {

    private static final Set<J.Modifier.Type> ACCESS_MODIFIERS = EnumSet.of(J.Modifier.Type.Public, J.Modifier.Type.Protected, J.Modifier.Type.Private);

    private MethodModifiers() {
    }

    /**
     * Whether the method carries at least one of the given annotations, by fully qualified name.
     */
    static boolean hasAnyAnnotation(J.MethodDeclaration method, Collection<String> annotationTypes) {
        List<J.Annotation> annotations = new ArrayList<>(method.getLeadingAnnotations());
        for (J.Modifier modifier : method.getModifiers()) {
            annotations.addAll(modifier.getAnnotations());
        }
        for (J.Annotation annotation : annotations) {
            JavaType type = annotation.getType();
            for (String annotationType : annotationTypes) {
                if (TypeUtils.isOfClassType(type, annotationType)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Removes a modifier, handing its leading whitespace to whatever now comes first so the declaration stays formatted.
     * A modifier that carries annotations of its own is left alone, so no annotation is ever lost.
     */
    static J.MethodDeclaration remove(J.MethodDeclaration method, J.Modifier.Type type) {
        List<J.Modifier> modifiers = new ArrayList<>(method.getModifiers());
        for (int i = 0; i < modifiers.size(); i++) {
            J.Modifier modifier = modifiers.get(i);
            if (modifier.getType() != type) {
                continue;
            }
            if (!modifier.getAnnotations().isEmpty()) {
                return method;
            }
            modifiers.remove(i);
            if (i == 0) {
                if (modifiers.isEmpty()) {
                    method = withPrefixAfterModifiers(method, modifier.getPrefix());
                } else {
                    modifiers.set(0, modifiers.get(0).withPrefix(modifier.getPrefix()));
                }
            }
            return method.withModifiers(modifiers);
        }
        return method;
    }

    /**
     * Adds a modifier in its conventional place, so {@code public final} becomes {@code public final synchronized}.
     */
    static J.MethodDeclaration add(J.MethodDeclaration method, J.Modifier.Type type) {
        if (method.hasModifier(type)) {
            return method;
        }
        List<J.Modifier> modifiers = new ArrayList<>(method.getModifiers());
        int index = 0;
        while (index < modifiers.size() && FieldModifiers.rank(modifiers.get(index).getType()) < FieldModifiers.rank(type)) {
            index++;
        }
        Space prefix = Space.SINGLE_SPACE;
        if (index == 0) {
            if (modifiers.isEmpty()) {
                prefix = prefixAfterModifiers(method);
                method = withPrefixAfterModifiers(method, Space.SINGLE_SPACE);
            } else {
                prefix = modifiers.get(0).getPrefix();
                modifiers.set(0, modifiers.get(0).withPrefix(Space.SINGLE_SPACE));
            }
        }
        modifiers.add(index, new J.Modifier(Tree.randomId(), prefix, Markers.EMPTY, keyword(type), type, Collections.emptyList()));
        return method.withModifiers(modifiers);
    }

    /**
     * Gives the method the requested access level, replacing any other access modifier.
     * A null access level means package-private.
     */
    static J.MethodDeclaration setAccess(J.MethodDeclaration method, J.Modifier.@Nullable Type access) {
        List<J.Modifier> modifiers = new ArrayList<>(method.getModifiers());
        for (int i = 0; i < modifiers.size(); i++) {
            J.Modifier modifier = modifiers.get(i);
            if (!ACCESS_MODIFIERS.contains(modifier.getType())) {
                continue;
            }
            if (modifier.getType() == access) {
                return method;
            }
            if (access == null) {
                return remove(method, modifier.getType());
            }
            modifiers.set(i, modifier.withType(access).withKeyword(keyword(access)));
            return method.withModifiers(modifiers);
        }
        if (access == null) {
            return method;
        }

        // Package-private today: insert the access modifier in front of every other modifier
        Space leading;
        if (modifiers.isEmpty()) {
            leading = prefixAfterModifiers(method);
            method = withPrefixAfterModifiers(method, Space.SINGLE_SPACE);
        } else {
            leading = modifiers.get(0).getPrefix();
            modifiers.set(0, modifiers.get(0).withPrefix(Space.SINGLE_SPACE));
        }
        modifiers.add(0, new J.Modifier(Tree.randomId(), leading, Markers.EMPTY, keyword(access), access, Collections.emptyList()));
        return method.withModifiers(modifiers);
    }

    private static String keyword(J.Modifier.Type type) {
        return type.name().toLowerCase();
    }

    /*
     * The element that directly follows the modifiers: type parameters, else the return type, else (for a constructor) the name.
     */
    private static Space prefixAfterModifiers(J.MethodDeclaration method) {
        J.TypeParameters typeParameters = method.getPadding().getTypeParameters();
        if (typeParameters != null) {
            return typeParameters.getPrefix();
        }
        if (method.getReturnTypeExpression() != null) {
            return method.getReturnTypeExpression().getPrefix();
        }
        return method.getName().getPrefix();
    }

    private static J.MethodDeclaration withPrefixAfterModifiers(J.MethodDeclaration method, Space prefix) {
        J.TypeParameters typeParameters = method.getPadding().getTypeParameters();
        if (typeParameters != null) {
            return method.getPadding().withTypeParameters(typeParameters.withPrefix(prefix));
        }
        if (method.getReturnTypeExpression() != null) {
            return method.withReturnTypeExpression(method.getReturnTypeExpression().withPrefix(prefix));
        }
        return method.withName(method.getName().withPrefix(prefix));
    }
}
