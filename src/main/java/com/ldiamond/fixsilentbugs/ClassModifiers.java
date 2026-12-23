package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Helpers that read the annotations of a class and remove its modifiers while keeping the surrounding formatting intact.
 */
final class ClassModifiers {

    private ClassModifiers() {
    }

    /**
     * Whether the class carries at least one of the given annotations, by fully qualified name.
     */
    static boolean hasAnyAnnotation(J.ClassDeclaration classDecl, Collection<String> annotationTypes) {
        for (J.Annotation annotation : annotations(classDecl)) {
            for (String annotationType : annotationTypes) {
                if (TypeUtils.isOfClassType(annotation.getType(), annotationType)) {
                    return true;
                }
            }
        }
        return false;
    }

    static List<J.Annotation> annotations(J.ClassDeclaration classDecl) {
        List<J.Annotation> annotations = new ArrayList<>(classDecl.getLeadingAnnotations());
        for (J.Modifier modifier : classDecl.getModifiers()) {
            annotations.addAll(modifier.getAnnotations());
        }
        return annotations;
    }

    /**
     * Removes a modifier, handing its leading whitespace to whatever now comes first so the declaration stays formatted.
     * A modifier that carries annotations of its own is left alone, so no annotation is ever lost.
     */
    static J.ClassDeclaration remove(J.ClassDeclaration classDecl, J.Modifier.Type type) {
        List<J.Modifier> modifiers = new ArrayList<>(classDecl.getModifiers());
        for (int i = 0; i < modifiers.size(); i++) {
            J.Modifier modifier = modifiers.get(i);
            if (modifier.getType() != type) {
                continue;
            }
            if (!modifier.getAnnotations().isEmpty()) {
                return classDecl;
            }
            modifiers.remove(i);
            if (i == 0) {
                if (modifiers.isEmpty()) {
                    J.ClassDeclaration.Kind kind = classDecl.getPadding().getKind();
                    classDecl = classDecl.getPadding().withKind(kind.withPrefix(modifier.getPrefix()));
                } else {
                    modifiers.set(0, modifiers.get(0).withPrefix(modifier.getPrefix()));
                }
            }
            return classDecl.withModifiers(modifiers);
        }
        return classDecl;
    }

    /**
     * The value of a {@code boolean} annotation attribute written as a literal, such as {@code proxyBeanMethods = false},
     * or {@code null} when the attribute is absent or not a literal.
     */
    static @Nullable Boolean booleanAttribute(J.Annotation annotation, String name) {
        if (annotation.getArguments() == null) {
            return null;
        }
        for (Object argument : annotation.getArguments()) {
            if (argument instanceof J.Assignment assignment &&
                assignment.getVariable() instanceof J.Identifier variable && name.equals(variable.getSimpleName()) &&
                assignment.getAssignment() instanceof J.Literal literal && literal.getValue() instanceof Boolean value) {
                return value;
            }
        }
        return null;
    }
}
