package com.ldiamond.fixsilentbugs;

import java.util.Collections;
import java.util.Set;

/**
 * A character class that holds one character, such as {@code [a]} or {@code [.]}, is that character written the long way.
 */
public class SingleCharacterClassesShouldBeReplaced extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Character classes of one character should be replaced by the character";
    }

    @Override
    public String getDescription() {
        return "Replaces a regex character class that holds a single character or escape, such as `[a]`, `[.]` or `[\\\\d]`, with that character or escape, escaped where it would otherwise mean something else.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6397");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        return Regex.transformTerms(regex, term -> {
            if (term.atom() instanceof Regex.CharClass charClass && !charClass.negated() && charClass.items().size() == 1) {
                String replacement = replacementFor(charClass.items().get(0));
                if (replacement != null && sameCharacters(charClass.print(), replacement, flags)) {
                    return term.withAtom(new Regex.Other(replacement));
                }
            }
            return term;
        });
    }

    /**
     * The text that stands for the class's only item outside a class: the character, escaped where needed, or the escape
     * itself, such as {@code \d}. Returns null for a range, which has no such text.
     */
    private static String replacementFor(Regex.ClassItem item) {
        if (item.isCharacter()) {
            return Regex.literalText(item.from());
        }
        return item.from() < 0 ? item.text() : null;
    }
}
