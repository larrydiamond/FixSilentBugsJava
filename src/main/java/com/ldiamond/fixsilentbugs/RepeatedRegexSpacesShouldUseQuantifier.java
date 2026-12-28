package com.ldiamond.fixsilentbugs;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Set;

/**
 * Several spaces in a row in a regex are easy to miscount when reading it: {@code "a   b"} could have two spaces or four.
 */
public class RepeatedRegexSpacesShouldUseQuantifier extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Repeated spaces in regular expressions should use a quantifier";
    }

    @Override
    public String getDescription() {
        return "Replaces two or more consecutive literal spaces in a regular expression with one space and a count, such as `\" {3}\"`.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6326");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        return Regex.transform(regex, alternation -> {
            List<Regex.Sequence> alternatives = new ArrayList<>();
            for (Regex.Sequence sequence : alternation.alternatives()) {
                List<Regex.Term> terms = new ArrayList<>();
                List<Regex.Term> old = sequence.terms();
                for (int i = 0; i < old.size(); i++) {
                    int run = 0;
                    while (i + run < old.size() && isPlainSpace(old.get(i + run))) {
                        run++;
                    }
                    if (run >= 2) {
                        terms.add(new Regex.Term(old.get(i).atom(), "{" + run + "}"));
                        i += run - 1;
                    } else {
                        terms.add(old.get(i));
                    }
                }
                alternatives.add(new Regex.Sequence(terms));
            }
            return new Regex.Alternation(alternatives);
        });
    }

    private static boolean isPlainSpace(Regex.Term term) {
        return term.quantifier().isEmpty() && term.atom() instanceof Regex.Literal literal && " ".equals(literal.text());
    }
}
