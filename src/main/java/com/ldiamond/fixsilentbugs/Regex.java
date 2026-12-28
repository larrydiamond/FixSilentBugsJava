package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * A small parser and printer for the parts of {@code java.util.regex} syntax that the regex recipes rewrite. It understands
 * literals, escapes, character classes, groups, alternation and quantifiers. Anything it does not fully understand, such
 * as {@code \Q..\E}, the comments flag or nested and intersected character classes, makes {@link #parse} return null, so
 * the regex is left as it is.
 */
final class Regex {

    private Regex() {
    }

    /** Alternatives separated by {@code |}. */
    record Alternation(List<Sequence> alternatives) {
        String print() {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < alternatives.size(); i++) {
                if (i > 0) {
                    text.append('|');
                }
                text.append(alternatives.get(i).print());
            }
            return text.toString();
        }
    }

    /** Terms matched one after another. */
    record Sequence(List<Term> terms) {
        String print() {
            StringBuilder text = new StringBuilder();
            for (Term term : terms) {
                text.append(term.print());
            }
            return text.toString();
        }
    }

    /** An atom and the quantifier written after it, such as {@code "*"}, {@code "{2,3}?"} or {@code ""}. */
    record Term(Atom atom, String quantifier) {
        String print() {
            return atom.print() + quantifier;
        }

        Term withQuantifier(String newQuantifier) {
            return new Term(atom, newQuantifier);
        }

        Term withAtom(Atom newAtom) {
            return new Term(newAtom, quantifier);
        }
    }

    sealed interface Atom permits Literal, Other, CharClass, Group {
        String print();
    }

    /** One character, as written: {@code a}, {@code \.} or {@code \t}. */
    record Literal(String text, int codePoint) implements Atom {
        @Override
        public String print() {
            return text;
        }
    }

    /** Anything else that is not a group or class: {@code .}, {@code ^}, {@code \d}, {@code \b}, {@code \1}, {@code (?i)}. */
    record Other(String text) implements Atom {
        @Override
        public String print() {
            return text;
        }
    }

    /** A character class of characters, ranges and escapes such as {@code \d}. */
    record CharClass(String text, boolean negated, List<ClassItem> items) implements Atom {
        @Override
        public String print() {
            return text;
        }

        static CharClass of(boolean negated, List<ClassItem> items) {
            StringBuilder text = new StringBuilder(negated ? "[^" : "[");
            for (ClassItem item : items) {
                text.append(item.text());
            }
            return new CharClass(text.append(']').toString(), negated, items);
        }
    }

    /**
     * One element of a character class: a character ({@code from == to}), a range, or an escape such as {@code \d}
     * ({@code from} is -1).
     */
    record ClassItem(String text, int from, int to) {
        boolean isCharacter() {
            return from >= 0 && from == to;
        }
    }

    /** A group: {@code open} is {@code (}, {@code (?:}, {@code (?=}, {@code (?<name>}, {@code (?i:} and so on. */
    record Group(String open, Alternation body) implements Atom {
        @Override
        public String print() {
            return open + body.print() + ")";
        }

        boolean isCapturing() {
            return "(".equals(open) || open.startsWith("(?<") && !open.startsWith("(?<=") && !open.startsWith("(?<!");
        }

        boolean isNonCapturing() {
            return "(?:".equals(open);
        }
    }

    /**
     * Parses a regular expression, or returns null when it uses syntax this parser does not handle.
     */
    static @Nullable Alternation parse(String regex) {
        Parser parser = new Parser(regex);
        try {
            Alternation alternation = parser.alternation();
            return parser.position == regex.length() ? alternation : null;
        } catch (Unsupported e) {
            return null;
        }
    }

    /**
     * Applies {@code rewrite} to every alternation, innermost first.
     */
    static Alternation transform(Alternation alternation, UnaryOperator<Alternation> rewrite) {
        List<Sequence> alternatives = new ArrayList<>(alternation.alternatives().size());
        for (Sequence sequence : alternation.alternatives()) {
            List<Term> terms = new ArrayList<>(sequence.terms().size());
            for (Term term : sequence.terms()) {
                if (term.atom() instanceof Group group) {
                    term = term.withAtom(new Group(group.open(), transform(group.body(), rewrite)));
                }
                terms.add(term);
            }
            alternatives.add(new Sequence(terms));
        }
        return rewrite.apply(new Alternation(alternatives));
    }

    /**
     * Applies {@code rewrite} to every term, innermost first.
     */
    static Alternation transformTerms(Alternation alternation, UnaryOperator<Term> rewrite) {
        return transform(alternation, a -> {
            List<Sequence> alternatives = new ArrayList<>();
            for (Sequence sequence : a.alternatives()) {
                List<Term> terms = new ArrayList<>();
                for (Term term : sequence.terms()) {
                    terms.add(rewrite.apply(term));
                }
                alternatives.add(new Sequence(terms));
            }
            return new Alternation(alternatives);
        });
    }

    /**
     * Whether the regex sets inline flags that include any of the given letters, as {@code (?x)} or {@code (?iU:..)}.
     */
    static boolean hasInlineFlag(String regex, String letters) {
        int at = regex.indexOf("(?");
        while (at >= 0) {
            int i = at + 2;
            while (i < regex.length() && (Character.isLetter(regex.charAt(i)) || regex.charAt(i) == '-')) {
                if (letters.indexOf(regex.charAt(i)) >= 0) {
                    return true;
                }
                i++;
            }
            at = regex.indexOf("(?", at + 1);
        }
        return false;
    }

    /**
     * How a literal character is written in a regex, escaped when it would otherwise mean something else.
     */
    static String literalText(int codePoint) {
        String character = new String(Character.toChars(codePoint));
        return "\\.[]{}()*+?^$|".indexOf(codePoint) >= 0 && codePoint < 128 ? "\\" + character : character;
    }

    private static final class Unsupported extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Unsupported() {
            super(null, null, false, false);
        }
    }

    private static final class Parser {
        private final String regex;
        private int position;

        Parser(String regex) {
            this.regex = regex;
        }

        Alternation alternation() {
            List<Sequence> alternatives = new ArrayList<>();
            alternatives.add(sequence());
            while (position < regex.length() && regex.charAt(position) == '|') {
                position++;
                alternatives.add(sequence());
            }
            return new Alternation(alternatives);
        }

        private Sequence sequence() {
            List<Term> terms = new ArrayList<>();
            while (position < regex.length() && regex.charAt(position) != '|' && regex.charAt(position) != ')') {
                Atom atom = atom();
                terms.add(new Term(atom, quantifier(atom)));
            }
            return new Sequence(terms);
        }

        private Atom atom() {
            char c = regex.charAt(position);
            switch (c) {
                case '(':
                    return group();
                case '[':
                    return charClass();
                case '\\':
                    return escape();
                case '.':
                case '^':
                case '$':
                    position++;
                    return new Other(String.valueOf(c));
                case '*':
                case '+':
                case '?':
                case '{':
                case '}':
                case ']':
                    throw new Unsupported();
                default:
                    int codePoint = regex.codePointAt(position);
                    position += Character.charCount(codePoint);
                    return new Literal(new String(Character.toChars(codePoint)), codePoint);
            }
        }

        private String quantifier(Atom atom) {
            int start = position;
            if (!skipQuantifierBase()) {
                return "";
            }
            if (at('?') || at('+')) {
                position++;
            }
            if (atom instanceof Other other && ("^".equals(other.text()) || "$".equals(other.text()))) {
                throw new Unsupported();
            }
            return regex.substring(start, position);
        }

        /*
         * Moves past *, +, ? or {n,m}, returning false when there is no quantifier here.
         */
        private boolean skipQuantifierBase() {
            if (at('*') || at('+') || at('?')) {
                position++;
                return true;
            }
            if (!at('{')) {
                return false;
            }
            int close = regex.indexOf('}', position);
            if (close < 0 || !regex.substring(position + 1, close).matches("\\d+(,\\d*)?")) {
                throw new Unsupported();
            }
            position = close + 1;
            return true;
        }

        private Atom group() {
            int start = position;
            position++;
            if (regex.startsWith("?", position) && skipGroupPrefix()) {
                return new Other(regex.substring(start, position));
            }
            String open = regex.substring(start, position);
            Alternation body = alternation();
            if (!at(')')) {
                throw new Unsupported();
            }
            position++;
            return new Group(open, body);
        }

        /*
         * Moves past the "?..." that follows "(", returning true when it was inline flags on their own, such as (?i).
         */
        private boolean skipGroupPrefix() {
            if (startsWithAny("?:", "?=", "?!", "?>")) {
                position += 2;
                return false;
            }
            if (startsWithAny("?<=", "?<!")) {
                position += 3;
                return false;
            }
            if (regex.startsWith("?<", position)) {
                int close = regex.indexOf('>', position);
                if (close < 0) {
                    throw new Unsupported();
                }
                position = close + 1;
                return false;
            }
            return skipInlineFlags();
        }

        /*
         * Moves past inline flags: (?i) on their own, returning true, or the start of (?i:...) as a group, returning false.
         */
        private boolean skipInlineFlags() {
            int i = position + 1;
            while (i < regex.length() && (Character.isLetter(regex.charAt(i)) || regex.charAt(i) == '-')) {
                i++;
            }
            if (i >= regex.length() || i == position + 1) {
                throw new Unsupported();
            }
            char end = regex.charAt(i);
            if (end != ')' && end != ':') {
                throw new Unsupported();
            }
            position = i + 1;
            return end == ')';
        }

        private Atom escape() {
            if (position + 1 >= regex.length()) {
                throw new Unsupported();
            }
            char next = regex.charAt(position + 1);
            int start = position;
            position += 2;
            int control = "tnrfae".indexOf(next);
            if (control >= 0) {
                return new Literal(regex.substring(start, position), "\t\n\r\f\u0007\u001b".charAt(control));
            }
            if ("dDsSwWhHvVbBAGZzRX".indexOf(next) >= 0) {
                return new Other(regex.substring(start, position));
            }
            if (next >= '1' && next <= '9') {
                while (position < regex.length() && Character.isDigit(regex.charAt(position))) {
                    position++;
                }
                return new Other(regex.substring(start, position));
            }
            if (next == 'p' || next == 'P') {
                if (!skipBracketed('{', '}')) {
                    skipPropertyLetter();
                }
                return new Other(regex.substring(start, position));
            }
            if (next == 'k') {
                if (!skipBracketed('<', '>')) {
                    throw new Unsupported();
                }
                return new Other(regex.substring(start, position));
            }
            if (Character.isLetterOrDigit(next)) {
                // Quoting, hexadecimal, Unicode, octal, control and named escapes, and anything else unusual
                throw new Unsupported();
            }
            return new Literal(regex.substring(start, position), next);
        }

        /*
         * Moves past text from open to close, such as {Alpha} or <name>, returning false when open is not next.
         */
        private boolean skipBracketed(char open, char close) {
            if (!at(open)) {
                return false;
            }
            int end = regex.indexOf(close, position);
            if (end < 0) {
                throw new Unsupported();
            }
            position = end + 1;
            return true;
        }

        /*
         * Moves past the one-letter property name in an escape such as \pL, refusing a \p or \P at the end.
         */
        private void skipPropertyLetter() {
            if (position >= regex.length()) {
                throw new Unsupported();
            }
            position++;
        }

        private Atom charClass() {
            int start = position;
            position++;
            boolean negated = at('^');
            if (negated) {
                position++;
            }
            List<ClassItem> items = new ArrayList<>();
            // A ] straight after [ or [^ is a literal, so the first item is read before looking for the end
            items.add(classItem());
            while (!at(']')) {
                items.add(classItem());
            }
            position++;
            return new CharClass(regex.substring(start, position), negated, Collections.unmodifiableList(items));
        }

        private ClassItem classItem() {
            if (position >= regex.length() || at('[') || regex.startsWith("&&", position)) {
                throw new Unsupported();
            }
            int itemStart = position;
            int from = classCharacter();
            int to = from;
            if (from >= 0 && position + 1 < regex.length() && at('-') && regex.charAt(position + 1) != ']') {
                position++;
                to = classCharacter();
                if (to < from) {
                    throw new Unsupported();
                }
            }
            return new ClassItem(regex.substring(itemStart, position), from, to);
        }

        private boolean at(char c) {
            return position < regex.length() && regex.charAt(position) == c;
        }

        private boolean startsWithAny(String... prefixes) {
            for (String prefix : prefixes) {
                if (regex.startsWith(prefix, position)) {
                    return true;
                }
            }
            return false;
        }

        /*
         * One character inside a class, returning its code point, or -1 for an escape that stands for several characters.
         */
        private int classCharacter() {
            char c = regex.charAt(position);
            if (c != '\\') {
                int codePoint = regex.codePointAt(position);
                position += Character.charCount(codePoint);
                return codePoint;
            }
            Atom escape = escape();
            if (escape instanceof Literal literal) {
                return literal.codePoint();
            }
            String text = escape.print();
            if (text.length() == 2 && "dDsSwWhHvV".indexOf(text.charAt(1)) >= 0 ||
                text.startsWith("\\p") || text.startsWith("\\P")) {
                return -1;
            }
            throw new Unsupported();
        }
    }
}
