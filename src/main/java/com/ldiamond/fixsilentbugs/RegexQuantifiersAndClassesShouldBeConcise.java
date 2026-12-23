package com.ldiamond.fixsilentbugs;

import org.jspecify.annotations.Nullable;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Collections;
import java.util.Set;

/**
 * Regular expressions are easier to read with the shorthands everyone knows: {@code *} rather than {@code {0,}} and {@code \\d} rather than {@code [0-9]}.
 */
public class RegexQuantifiersAndClassesShouldBeConcise extends RegexLiterals {

    @Override
    public String getDisplayName() {
        return "Regex quantifiers and character classes should be written concisely";
    }

    @Override
    public String getDescription() {
        return "Replaces `{0,}` with `*`, `{1,}` with `+`, `{0,1}` with `?` and `{n,n}` with `{n}`, and the classes `[0-9]`, `[^0-9]`, `[a-zA-Z0-9_]` and `[^a-zA-Z0-9_]` with `\\\\d`, `\\\\D`, `\\\\w` and `\\\\W`. The classes are left alone with `UNICODE_CHARACTER_CLASS`, which widens `\\\\d` and `\\\\w` to other scripts.";
    }

    @Override
    public Set<String> getTags() {
        return Collections.singleton("RSPEC-S6353");
    }

    @Override
    Regex.Alternation rewrite(Regex.Alternation regex, Set<String> flags) {
        boolean unicodeClasses = flags.contains("UNICODE_CHARACTER_CLASS") || Regex.hasInlineFlag(regex.print(), "U");
        return Regex.transformTerms(regex, term -> {
            Regex.Term t = term.withQuantifier(conciseQuantifier(term.quantifier()));
            if (!unicodeClasses && t.atom() instanceof Regex.CharClass charClass) {
                String shorthand = shorthand(charClass);
                if (shorthand != null && sameCharacters(charClass.print(), shorthand, flags)) {
                    return t.withAtom(new Regex.Other(shorthand));
                }
            }
            return t;
        });
    }

    private static final Pattern RANGE = Pattern.compile("\\{(\\d+),(\\d*)}([?+]?)");

    private static String conciseQuantifier(String quantifier) {
        Matcher range = RANGE.matcher(quantifier);
        if (!range.matches()) {
            return quantifier;
        }
        String min = range.group(1);
        String max = range.group(2);
        String suffix = range.group(3);
        if ("0".equals(min) && max.isEmpty()) {
            return "*" + suffix;
        }
        if ("1".equals(min) && max.isEmpty()) {
            return "+" + suffix;
        }
        if ("0".equals(min) && "1".equals(max)) {
            return "?" + suffix;
        }
        if (min.equals(max)) {
            return "{" + min + "}" + suffix;
        }
        return quantifier;
    }

    /*
     * The shorthand for a class of exactly the digits or exactly the word characters, or null.
     */
    private static @Nullable String shorthand(Regex.CharClass charClass) {
        Set<Integer> characters = new HashSet<>();
        for (Regex.ClassItem item : charClass.items()) {
            if (item.from() < 0) {
                return null;
            }
            for (int c = item.from(); c <= item.to(); c++) {
                characters.add(c);
            }
        }
        if (characters.equals(range('0', '9'))) {
            return charClass.negated() ? "\\D" : "\\d";
        }
        Set<Integer> word = range('0', '9');
        word.addAll(range('a', 'z'));
        word.addAll(range('A', 'Z'));
        word.add((int) '_');
        if (characters.equals(word)) {
            return charClass.negated() ? "\\W" : "\\w";
        }
        return null;
    }

    private static Set<Integer> range(char from, char to) {
        Set<Integer> characters = new HashSet<>();
        for (int c = from; c <= to; c++) {
            characters.add(c);
        }
        return characters;
    }
}
