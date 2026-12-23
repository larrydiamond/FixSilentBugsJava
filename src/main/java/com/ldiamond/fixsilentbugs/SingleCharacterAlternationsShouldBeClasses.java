package com.ldiamond.fixsilentbugs;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Set;

/**
 * {@code (a|b|c)} and {@code [abc]} match the same, but the class says it in one step and doesn't backtrack through alternatives.
 */
public class SingleCharacterAlternationsShouldBeClasses extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Single-character alternations should be character classes";
    }

    @Override
    public String getDescription() {
        return "Replaces a regex alternation of single characters, such as `a|b|c` or `(?:x|y)`, with a character class, `[abc]` or `[xy]`. A capturing group keeps its parentheses around the class, so group numbers stay the same.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6035");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        Regex.Alternation classes = Regex.transform(regex, alternation -> {
            if (alternation.alternatives().size() < 2) {
                return alternation;
            }
            List<Regex.ClassItem> items = new ArrayList<>();
            for (Regex.Sequence sequence : alternation.alternatives()) {
                if (sequence.terms().size() != 1 || !sequence.terms().get(0).quantifier().isEmpty() ||
                    !(sequence.terms().get(0).atom() instanceof Regex.Literal literal)) {
                    return alternation;
                }
                items.add(new Regex.ClassItem(classText(literal), literal.codePoint(), literal.codePoint()));
            }
            Regex.Term term = new Regex.Term(Regex.CharClass.of(false, items), "");
            return new Regex.Alternation(List.of(new Regex.Sequence(List.of(term))));
        });
        return Regex.transformTerms(classes, term -> {
            if (term.atom() instanceof Regex.Group group && group.isNonCapturing() &&
                group.body().alternatives().size() == 1 && group.body().alternatives().get(0).terms().size() == 1 &&
                group.body().alternatives().get(0).terms().get(0).quantifier().isEmpty() &&
                group.body().alternatives().get(0).terms().get(0).atom() instanceof Regex.CharClass charClass &&
                !group.print().equals(regex.print())) {
                return term.withAtom(charClass);
            }
            return term;
        });
    }

    /*
     * How the literal is written inside a class, where \\, [, ], ^, - and & need an escape and . * + ? and the like don't.
     */
    private static String classText(Regex.Literal literal) {
        if (literal.text().startsWith("\\") && Character.isLetter(literal.text().charAt(1))) {
            return literal.text();
        }
        String character = new String(Character.toChars(literal.codePoint()));
        return "\\[]^-&".contains(character) ? "\\" + character : character;
    }
}
