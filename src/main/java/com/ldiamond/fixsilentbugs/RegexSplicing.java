package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Removes non-capturing groups from a sequence of regex terms, keeping their contents in place.
 */
final class RegexSplicing {

    private RegexSplicing() {
    }

    /**
     * Replaces each unquantified non-capturing group that {@code unwrap} accepts with the terms of its only alternative,
     * unless that would join a back reference such as {@code \1} to a digit that follows, turning it into {@code \10}.
     */
    static List<Regex.Term> splice(List<Regex.Term> terms, Predicate<Regex.Group> unwrap) {
        List<Regex.Term> result = new ArrayList<>();
        for (int i = 0; i < terms.size(); i++) {
            Regex.Term term = terms.get(i);
            if (term.atom() instanceof Regex.Group group && group.isNonCapturing() && term.quantifier().isEmpty() &&
                group.body().alternatives().size() == 1 && unwrap.test(group)) {
                List<Regex.Term> inside = group.body().alternatives().get(0).terms();
                Regex.@Nullable Term before = inside.isEmpty() ? lastOf(result) : inside.get(inside.size() - 1);
                Regex.@Nullable Term after = i + 1 < terms.size() ? terms.get(i + 1) : null;
                if (!joinsBackReference(before, after) && !joinsBackReference(lastOf(result), inside.isEmpty() ? after : inside.get(0))) {
                    result.addAll(inside);
                    continue;
                }
            }
            result.add(term);
        }
        return result;
    }

    private static Regex.@Nullable Term lastOf(List<Regex.Term> terms) {
        return terms.isEmpty() ? null : terms.get(terms.size() - 1);
    }

    private static boolean joinsBackReference(Regex.@Nullable Term before, Regex.@Nullable Term after) {
        return before != null && after != null && before.quantifier().isEmpty() &&
               before.atom() instanceof Regex.Other other && other.text().matches("\\\\\\d+") &&
               after.atom().print().length() > 0 && Character.isDigit(after.atom().print().charAt(0));
    }

    /**
     * Whether the sequence holds a capturing group, at any depth.
     */
    static boolean hasCapturingGroup(Regex.Sequence sequence) {
        for (Regex.Term term : sequence.terms()) {
            if (term.atom() instanceof Regex.Group group) {
                if (group.isCapturing()) {
                    return true;
                }
                for (Regex.Sequence inner : group.body().alternatives()) {
                    if (hasCapturingGroup(inner)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
