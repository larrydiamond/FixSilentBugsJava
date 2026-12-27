package com.ldiamond.fixsilentbugs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegexParserTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "", "abc", "a|b|c", "a*b+c?", "a{2}b{2,}c{2,5}", "a*?b+?c??d{2}?", "a*+b++c?+d{2,3}+",
            "^a$", ".\\.", "\\d\\D\\s\\S\\w\\W\\b\\B\\A\\z\\Z\\G\\R\\X\\h\\H\\v\\V", "\\t\\n\\r\\f\\a\\e",
            "(a)\\1", "(a)(b)(c)(d)(e)(f)(g)(h)(i)(j)\\10", "(?<year>\\d{4})\\k<year>", "\\p{L}\\P{Lu}\\pL",
            "(?:a|b)", "(?=a)(?!b)(?<=c)(?<!d)(?>e)", "(?i)a(?-i)b(?i-s:c)", "[abc]", "[^abc]", "[a-z0-9_]",
            "[]a]", "[^]a]", "[a-]", "[\\d\\s]", "[\\]\\[]", "[\\p{L}x]", "[\\t-\\r]", "€ü", "\uD83D\uDE00+",
            "a\\-b", "\\\\", "x(?:a(?:b|c)d)*y"})
    void printsWhatItParsed(String regex) {
        Regex.Alternation parsed = Regex.parse(regex);
        assertNotNull(parsed, regex);
        assertEquals(regex, parsed.print());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "*a", "a**", "+", "?", "a{", "a{x}", "a{1", "}", "]", "(", "(a", "a)", "[a", "[a&&b]", "[a[b]]",
            "[z-a]", "^*", "a$+", "\\", "\\Qa\\E", "\\x41", "\\u0041", "\\0101", "\\cA", "\\N{SPACE}", "\\kname",
            "\\k<name", "\\p{L", "\\p", "a\\P", "[\\p]", "(?<name", "(?", "(?)", "(?i", "(?i;a)", "[\\b]", "[\\1]", "[a-\\d]"})
    void refusesSyntaxItDoesNotHandle(String regex) {
        assertNull(Regex.parse(regex), regex);
    }

    @Test
    void readsTheStructure() {
        Regex.Alternation parsed = Regex.parse("ab|(c)+|[^d-f]{2}|\\.");
        assertNotNull(parsed);
        List<Regex.Sequence> alternatives = parsed.alternatives();
        assertEquals(4, alternatives.size());
        assertEquals(2, alternatives.get(0).terms().size());

        Regex.Term group = alternatives.get(1).terms().get(0);
        assertEquals("+", group.quantifier());
        Regex.Group g = assertInstanceOf(Regex.Group.class, group.atom());
        assertEquals("(", g.open());
        assertTrue(g.isCapturing());

        Regex.CharClass charClass = assertInstanceOf(Regex.CharClass.class, alternatives.get(2).terms().get(0).atom());
        assertTrue(charClass.negated());
        assertEquals(1, charClass.items().size());
        assertEquals('d', charClass.items().get(0).from());
        assertEquals('f', charClass.items().get(0).to());
        assertFalse(charClass.items().get(0).isCharacter());
        assertEquals("{2}", alternatives.get(2).terms().get(0).quantifier());

        Regex.Literal dot = assertInstanceOf(Regex.Literal.class, alternatives.get(3).terms().get(0).atom());
        assertEquals('.', dot.codePoint());
        assertEquals("\\.", dot.text());
    }

    @Test
    void readsCodePointsOfLiterals() {
        Regex.Alternation parsed = Regex.parse("a\\t\\n\\r\\f\\a\\e\uD83D\uDE00[\\t\\-]");
        assertNotNull(parsed);
        List<Regex.Term> terms = parsed.alternatives().get(0).terms();
        int[] expected = {'a', '\t', '\n', '\r', '\f', 7, 27, 0x1F600};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], ((Regex.Literal) terms.get(i).atom()).codePoint());
        }
        Regex.CharClass charClass = (Regex.CharClass) terms.get(expected.length).atom();
        assertEquals('\t', charClass.items().get(0).from());
        assertTrue(charClass.items().get(0).isCharacter());
        assertEquals('-', charClass.items().get(1).from());
    }

    @Test
    void escapesInClassesStandForSeveralCharacters() {
        Regex.CharClass charClass = (Regex.CharClass) Regex.parse("[\\dx]").alternatives().get(0).terms().get(0).atom();
        assertEquals(-1, charClass.items().get(0).from());
        assertFalse(charClass.items().get(0).isCharacter());
        assertTrue(charClass.items().get(1).isCharacter());
    }

    @Test
    void tellsCapturingGroupsApart() {
        assertTrue(group("(a)").isCapturing());
        assertTrue(group("(?<name>a)").isCapturing());
        assertFalse(group("(?:a)").isCapturing());
        assertTrue(group("(?:a)").isNonCapturing());
        assertFalse(group("(a)").isNonCapturing());
        assertFalse(group("(?=a)").isCapturing());
        assertFalse(group("(?<=a)").isCapturing());
        assertFalse(group("(?<!a)").isCapturing());
        assertFalse(group("(?i:a)").isCapturing());
        assertFalse(group("(?i:a)").isNonCapturing());
    }

    @Test
    void findsInlineFlags() {
        assertTrue(Regex.hasInlineFlag("(?x)a", "x"));
        assertTrue(Regex.hasInlineFlag("a(?ix:b)", "x"));
        assertTrue(Regex.hasInlineFlag("a(?-x)b", "x"));
        assertTrue(Regex.hasInlineFlag("(?i)(?U)", "U"));
        assertFalse(Regex.hasInlineFlag("(?i)a", "x"));
        assertFalse(Regex.hasInlineFlag("(?:x)", "x"));
        assertFalse(Regex.hasInlineFlag("x(?", "x"));
    }

    @Test
    void escapesLiteralsThatWouldMeanSomethingElse() {
        assertEquals("a", Regex.literalText('a'));
        assertEquals(" ", Regex.literalText(' '));
        assertEquals("\\.", Regex.literalText('.'));
        assertEquals("\\|", Regex.literalText('|'));
        assertEquals("\\\\", Regex.literalText('\\'));
        assertEquals("-", Regex.literalText('-'));
        assertEquals("é", Regex.literalText('é'));
    }

    @Test
    void comparesCharacterClassesUnderFlags() {
        assertTrue(RegexLiterals.sameCharacters("[0-9]", "\\d", Set.of()));
        assertFalse(RegexLiterals.sameCharacters("[0-9]", "\\d", Set.of("UNICODE_CHARACTER_CLASS")));
        assertFalse(RegexLiterals.sameCharacters("[a-z]", "[a-y]", Set.of()));
        assertFalse(RegexLiterals.sameCharacters("[a]", "[A]", Set.of()));
        assertTrue(RegexLiterals.sameCharacters("[a]", "[A]", Set.of("CASE_INSENSITIVE")));
        assertFalse(RegexLiterals.sameCharacters("[é]", "[É]", Set.of("CASE_INSENSITIVE")));
        assertTrue(RegexLiterals.sameCharacters("[é]", "[É]", Set.of("CASE_INSENSITIVE", "UNICODE_CASE")));
        assertFalse(RegexLiterals.sameCharacters("[\uFFFE]", "[\uFFFD]", Set.of()));
        assertFalse(RegexLiterals.sameCharacters("[", "a", Set.of()));
    }

    @Test
    void writesJavaStringLiterals() {
        assertEquals("\"a\\\\.b\\\"\\n\\r\\t\\f\\b\\u0001\\u007fé\"", RegexLiterals.javaString("a\\.b\"\n\r\t\f\b\u0001\u007fé"));
    }

    private static Regex.Group group(String regex) {
        return (Regex.Group) Regex.parse(regex).alternatives().get(0).terms().get(0).atom();
    }
}
