package com.ldiamond.fixsilentbugs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Collections;
import java.util.Set;

/**
 * An alternative written twice, as in {@code cat|dog|cat}, can never be the one that matches the second time, and is usually a typo for something else.
 */
public class RedundantRegexAlternativesShouldBeRemoved extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Regex alternatives should not be repeated";
    }

    @Override
    public String getDescription() {
        return "Removes regex alternatives that repeat an earlier alternative exactly, such as the second `cat` in `cat|dog|cat`. Alternatives that contain a capturing group are left alone, since removing them would renumber the groups.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S5855");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        return Regex.transform(regex, alternation -> {
            Set<String> seen = new HashSet<>();
            List<Regex.Sequence> kept = new ArrayList<>();
            for (Regex.Sequence sequence : alternation.alternatives()) {
                if (seen.add(sequence.print()) || RegexSplicing.hasCapturingGroup(sequence)) {
                    kept.add(sequence);
                }
            }
            return new Regex.Alternation(kept);
        });
    }
}
