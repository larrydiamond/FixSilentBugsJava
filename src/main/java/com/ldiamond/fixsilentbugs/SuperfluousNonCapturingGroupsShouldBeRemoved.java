package com.ldiamond.fixsilentbugs;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Set;

/**
 * A non-capturing group without a quantifier groups nothing: {@code (?:abc)def} matches what {@code abcdef} does.
 */
public class SuperfluousNonCapturingGroupsShouldBeRemoved extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Non-capturing groups without a quantifier should be removed";
    }

    @Override
    public String getDescription() {
        return "Removes `(?:...)` groups that have no quantifier and no alternation inside, or that make up a whole alternative on their own, keeping their contents.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6395");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        return Regex.transform(regex, alternation -> {
            if (alternation.alternatives().size() == 1 && alternation.alternatives().get(0).terms().size() == 1 &&
                alternation.alternatives().get(0).terms().get(0).atom() instanceof Regex.Group group &&
                group.isNonCapturing() && alternation.alternatives().get(0).terms().get(0).quantifier().isEmpty() &&
                !group.body().print().isEmpty()) {
                return group.body();
            }
            List<Regex.Sequence> alternatives = new ArrayList<>();
            for (Regex.Sequence sequence : alternation.alternatives()) {
                alternatives.add(new Regex.Sequence(RegexSplicing.splice(sequence.terms(), group ->
                        group.body().alternatives().size() == 1 && !group.body().print().isEmpty())));
            }
            return new Regex.Alternation(alternatives);
        });
    }
}
