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
                alternatives.add(new Regex.Sequence(collapseSpaces(sequence.terms())));
            }
            return new Regex.Alternation(alternatives);
        });
    }

    private static List<Regex.Term> collapseSpaces(List<Regex.Term> old) {
        List<Regex.Term> terms = new ArrayList<>();
        int i = 0;
        while (i < old.size()) {
            int run = spaceRunAt(old, i);
            if (run >= 2) {
                terms.add(new Regex.Term(old.get(i).atom(), "{" + run + "}"));
                i += run;
            } else {
                terms.add(old.get(i));
                i++;
            }
        }
        return terms;
    }

    private static int spaceRunAt(List<Regex.Term> terms, int start) {
        int end = start;
        while (end < terms.size() && isPlainSpace(terms.get(end))) {
            end++;
        }
        return end - start;
    }

    private static boolean isPlainSpace(Regex.Term term) {
        return term.quantifier().isEmpty() && term.atom() instanceof Regex.Literal literal && " ".equals(literal.text());
    }
}
