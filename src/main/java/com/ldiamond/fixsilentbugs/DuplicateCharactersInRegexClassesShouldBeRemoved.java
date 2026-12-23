package com.ldiamond.fixsilentbugs;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Set;

/**
 * A character that a class already holds, alone or in a range, adds nothing when it appears again, and often means a different character was intended.
 */
public class DuplicateCharactersInRegexClassesShouldBeRemoved extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Character classes in regular expressions should not contain the same character twice";
    }

    @Override
    public String getDescription() {
        return "Removes characters from a regex character class that the class already holds, such as the second `a` in `[aab]` or the `5` in `[0-95]`, and repeated identical ranges.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S5869");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        return Regex.transformTerms(regex, term -> {
            if (!(term.atom() instanceof Regex.CharClass charClass)) {
                return term;
            }
            List<Regex.ClassItem> kept = new ArrayList<>();
            List<Regex.ClassItem> items = charClass.items();
            for (int i = 0; i < items.size(); i++) {
                if (!isRepeated(items, i)) {
                    kept.add(items.get(i));
                }
            }
            if (kept.size() == items.size()) {
                return term;
            }
            Regex.CharClass rewritten = Regex.CharClass.of(charClass.negated(), kept);
            return sameCharacters(charClass.print(), rewritten.print(), flags) ? term.withAtom(rewritten) : term;
        });
    }

    /*
     * A character or range that another item of the class already covers: any range, or an identical earlier item.
     */
    private static boolean isRepeated(List<Regex.ClassItem> items, int index) {
        Regex.ClassItem item = items.get(index);
        if (item.from() < 0) {
            return false;
        }
        for (int i = 0; i < items.size(); i++) {
            Regex.ClassItem other = items.get(i);
            if (i == index || other.from() < 0) {
                continue;
            }
            boolean identical = other.from() == item.from() && other.to() == item.to();
            if (identical ? i < index : other.from() <= item.from() && item.to() <= other.to() && other.from() != other.to()) {
                return true;
            }
        }
        return false;
    }
}
