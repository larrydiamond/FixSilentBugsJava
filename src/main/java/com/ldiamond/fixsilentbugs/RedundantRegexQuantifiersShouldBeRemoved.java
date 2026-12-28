package com.ldiamond.fixsilentbugs;

import java.util.Collections;
import java.util.Set;

/**
 * A {@code {1}} quantifier repeats its atom exactly once, which is what the atom does without it.
 */
public class RedundantRegexQuantifiersShouldBeRemoved extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Superfluous `{1}` regex quantifiers should be removed";
    }

    @Override
    public String getDescription() {
        return "Removes `{1}` and `{1,1}` quantifiers from regular expressions, since an atom matches once without them.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6396");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        return Regex.transformTerms(regex, term -> term.quantifier().matches("\\{1(,1)?}[?+]?") ? term.withQuantifier("") : term);
    }
}
