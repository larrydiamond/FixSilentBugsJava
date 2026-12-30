package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.J.Modifier.Type;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the modifier helpers directly, on one method at a time, including the cases no recipe test reaches.
 */
class MethodModifiersTest {

    private static final List<String> DEPRECATED = List.of("java.lang.Deprecated");

    /** The file each parsed method came from, by method id, which the helpers keep, so a changed method can be printed. */
    private static final Map<UUID, J.CompilationUnit> SOURCES = new ConcurrentHashMap<>();

    // hasAnyAnnotation

    @Test
    void findsLeadingAnnotations() {
        assertTrue(MethodModifiers.hasAnyAnnotation(method("@Deprecated public void m() {}"), DEPRECATED));
    }

    @Test
    void findsAnnotationsBetweenModifiers() {
        J.MethodDeclaration method = method("public @Deprecated final void m() {}");
        assertTrue(method.getLeadingAnnotations().isEmpty(), "the annotation belongs to a modifier");
        assertTrue(MethodModifiers.hasAnyAnnotation(method, DEPRECATED));
    }

    @Test
    void matchesAnyOfSeveralAnnotationTypes() {
        assertTrue(MethodModifiers.hasAnyAnnotation(method("@Deprecated void m() {}"),
                List.of("org.example.Missing", "java.lang.Deprecated")));
    }

    @Test
    void ignoresOtherAnnotations() {
        assertFalse(MethodModifiers.hasAnyAnnotation(method("@SuppressWarnings(\"x\") void m() {}"), DEPRECATED));
        assertFalse(MethodModifiers.hasAnyAnnotation(method("void m() {}"), DEPRECATED));
    }

    // remove

    @Test
    void removesAModifierFromTheMiddle() {
        assertEquals("public final void m() {}", change("public static final void m() {}",
                m -> MethodModifiers.remove(m, Type.Static)));
    }

    @Test
    void removesTheFirstModifierAndKeepsItsIndentation() {
        assertEquals("static void m() {}", change("private static void m() {}",
                m -> MethodModifiers.remove(m, Type.Private)));
    }

    @Test
    void removesTheOnlyModifierBeforeTheReturnType() {
        assertEquals("void m() {}", change("final void m() {}", m -> MethodModifiers.remove(m, Type.Final)));
    }

    @Test
    void removesTheOnlyModifierBeforeTypeParameters() {
        assertEquals("<T> T m(T t) { return t; }", change("static <T> T m(T t) { return t; }",
                m -> MethodModifiers.remove(m, Type.Static)));
    }

    @Test
    void removesTheOnlyModifierOfAConstructor() {
        assertEquals("Sample() {}", change("private Sample() {}", m -> MethodModifiers.remove(m, Type.Private)));
    }

    @Test
    void leavesAMethodWithoutTheModifierAlone() {
        J.MethodDeclaration method = method("public final void m() {}");
        assertSame(method, MethodModifiers.remove(method, Type.Static));
        J.MethodDeclaration bare = method("void m() {}");
        assertSame(bare, MethodModifiers.remove(bare, Type.Static));
    }

    @Test
    void neverRemovesAModifierThatCarriesAnAnnotation() {
        J.MethodDeclaration method = method("public @Deprecated final void m() {}");
        assertSame(method, MethodModifiers.remove(method, Type.Final));
    }

    // add

    @Test
    void addsAModifierInItsConventionalPlace() {
        J.MethodDeclaration added = MethodModifiers.add(method("public final void m() {}"), Type.Synchronized);
        assertEquals("public final synchronized void m() {}", print(added));
        assertEquals("synchronized", added.getModifiers().get(2).getKeyword());
    }

    @Test
    void addsAModifierBetweenOthers() {
        assertEquals("public static final void m() {}", change("public final void m() {}",
                m -> MethodModifiers.add(m, Type.Static)));
    }

    @Test
    void addsAModifierInFrontOfTheOthers() {
        assertEquals("public static void m() {}", change("static void m() {}", m -> MethodModifiers.add(m, Type.Public)));
    }

    @Test
    void addsTheOnlyModifierBeforeTheReturnType() {
        assertEquals("synchronized void m() {}", change("void m() {}", m -> MethodModifiers.add(m, Type.Synchronized)));
    }

    @Test
    void addsTheOnlyModifierBeforeTypeParameters() {
        assertEquals("static <T> T m(T t) { return t; }", change("<T> T m(T t) { return t; }",
                m -> MethodModifiers.add(m, Type.Static)));
    }

    @Test
    void doesNotAddAModifierTwice() {
        J.MethodDeclaration method = method("public synchronized void m() {}");
        assertSame(method, MethodModifiers.add(method, Type.Synchronized));
    }

    // setAccess

    @Test
    void replacesTheAccessModifier() {
        J.MethodDeclaration changed = MethodModifiers.setAccess(method("private static void m() {}"), Type.Public);
        assertEquals("public static void m() {}", print(changed));
        assertEquals(Type.Public, changed.getModifiers().get(0).getType());
        assertEquals("public", changed.getModifiers().get(0).getKeyword());
    }

    @Test
    void findsTheAccessModifierAfterOthers() {
        assertEquals("static protected void m() {}", change("static private void m() {}",
                m -> MethodModifiers.setAccess(m, Type.Protected)));
    }

    @Test
    void leavesTheRequestedAccessAlone() {
        J.MethodDeclaration method = method("public static void m() {}");
        assertSame(method, MethodModifiers.setAccess(method, Type.Public));
    }

    @Test
    void makesAMethodPackagePrivate() {
        assertEquals("static void m() {}", change("private static void m() {}", m -> MethodModifiers.setAccess(m, null)));
        assertEquals("void m() {}", change("protected void m() {}", m -> MethodModifiers.setAccess(m, null)));
    }

    @Test
    void leavesAPackagePrivateMethodPackagePrivate() {
        J.MethodDeclaration method = method("static void m() {}");
        assertSame(method, MethodModifiers.setAccess(method, null));
        J.MethodDeclaration bare = method("void m() {}");
        assertSame(bare, MethodModifiers.setAccess(bare, null));
    }

    @Test
    void addsAccessInFrontOfOtherModifiers() {
        assertEquals("public static final void m() {}", change("static final void m() {}",
                m -> MethodModifiers.setAccess(m, Type.Public)));
    }

    @Test
    void addsAccessToAMethodWithoutModifiers() {
        J.MethodDeclaration changed = MethodModifiers.setAccess(method("void m() {}"), Type.Protected);
        assertEquals("protected void m() {}", print(changed));
        assertEquals("protected", changed.getModifiers().get(0).getKeyword());
    }

    @Test
    void addsAccessBeforeTypeParameters() {
        assertEquals("public <T> T m(T t) { return t; }", change("<T> T m(T t) { return t; }",
                m -> MethodModifiers.setAccess(m, Type.Public)));
    }

    @Test
    void addsAccessToAConstructor() {
        assertEquals("public Sample() {}", change("Sample() {}", m -> MethodModifiers.setAccess(m, Type.Public)));
    }

    // Helpers: each source is one member of class Sample, and is printed back as that member alone

    private static J.MethodDeclaration method(String member) {
        J.CompilationUnit source = parse(member);
        J.MethodDeclaration[] found = new J.MethodDeclaration[1];
        new JavaIsoVisitor<Integer>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, Integer p) {
                found[0] = method;
                return method;
            }
        }.visit(source, 0);
        SOURCES.put(found[0].getId(), source);
        return found[0];
    }

    private static String change(String member, UnaryOperator<J.MethodDeclaration> change) {
        return print(change.apply(method(member)));
    }

    private static String print(J.MethodDeclaration method) {
        return method.printTrimmed(new Cursor(new Cursor(null, SOURCES.get(method.getId())), method));
    }

    private static J.CompilationUnit parse(String member) {
        ExecutionContext ctx = new InMemoryExecutionContext(Throwable::printStackTrace);
        return (J.CompilationUnit) JavaParser.fromJavaVersion().build()
                .parse(ctx, "class Sample {\n    " + member + "\n}\n")
                .findFirst()
                .orElseThrow();
    }
}
