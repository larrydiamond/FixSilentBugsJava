package com.ldiamond.fixsilentbugs;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Set;

/**
 * An empty non-capturing group, {@code (?:)}, matches nothing and leaves the regex as it would be without it.
 */
public class EmptyRegexGroupsShouldBeRemoved extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Empty regex groups should be removed";
    }

    @Override
    public String getDescription() {
        return "Removes empty non-capturing groups, `(?:)`, from regular expressions. Empty capturing groups are left alone, since removing them would renumber the groups after them.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6331");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        return Regex.transform(regex, alternation -> {
            List<Regex.Sequence> alternatives = new ArrayList<>();
            for (Regex.Sequence sequence : alternation.alternatives()) {
                alternatives.add(new Regex.Sequence(RegexSplicing.splice(sequence.terms(), group -> group.body().print().isEmpty())));
            }
            return new Regex.Alternation(alternatives);
        });
    }
}
