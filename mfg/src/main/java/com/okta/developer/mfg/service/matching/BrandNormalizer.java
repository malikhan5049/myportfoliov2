package com.okta.developer.mfg.service.matching;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalises raw brand names and website URLs for brand matching. English text is lowercased, punctuation and
 * legal suffixes are stripped and whitespace is collapsed; Arabic text has diacritics and tatweel removed and
 * alef, ya and ta marbuta variants unified. Meaningful digits and model tokens are preserved.
 */
public final class BrandNormalizer {

    private static final Pattern PROTOCOL = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://");
    private static final Pattern DIACRITICS = Pattern.compile("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]");
    private static final Pattern TATWEEL = Pattern.compile("\\u0640");
    private static final Pattern APOSTROPHES = Pattern.compile("['\\u2018\\u2019`]");
    private static final Pattern PUNCTUATION = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static final Set<String> TRAILING_LEGAL = Set.of(
        "llc",
        "co",
        "company",
        "inc",
        "ltd",
        "corp",
        "establishment",
        "مؤسسه",
        "شركه",
        "محدوده"
    );
    private static final Set<String> LEADING_LEGAL = Set.of("شركه", "مؤسسه");
    private static final List<List<String>> TRAILING_SEQUENCES = List.of(List.of("l", "l", "c"), List.of("ذ", "م", "م"));

    private BrandNormalizer() {}

    /** Normalises a raw brand name for matching: Arabic variants unified, lowercase, punctuation/legal suffixes stripped. */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String text = normalizeArabic(raw).toLowerCase(Locale.ROOT);
        text = APOSTROPHES.matcher(text).replaceAll("");
        text = PUNCTUATION.matcher(text).replaceAll(" ").trim();
        if (text.isEmpty()) {
            return "";
        }
        List<String> tokens = new ArrayList<>(List.of(WHITESPACE.split(text)));
        boolean changed = true;
        while (changed && !tokens.isEmpty()) {
            changed = false;
            if (!tokens.isEmpty() && LEADING_LEGAL.contains(tokens.get(0))) {
                tokens.remove(0);
                changed = true;
            }
            if (!tokens.isEmpty() && TRAILING_LEGAL.contains(tokens.get(tokens.size() - 1))) {
                tokens.remove(tokens.size() - 1);
                changed = true;
            }
            for (List<String> sequence : TRAILING_SEQUENCES) {
                if (endsWith(tokens, sequence)) {
                    tokens.subList(tokens.size() - sequence.size(), tokens.size()).clear();
                    changed = true;
                    break;
                }
            }
        }
        return String.join(" ", tokens);
    }

    /**
     * Normalises Arabic script variants: strips diacritics and tatweel, maps alef variants to alef, ya maqsura to
     * ya and ta marbuta to ha. Non-Arabic characters are returned unchanged.
     */
    public static String normalizeArabic(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String text = TATWEEL.matcher(raw).replaceAll("");
        text = DIACRITICS.matcher(text).replaceAll("");
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\u0623', '\u0625', '\u0622', '\u0671' -> out.append('\u0627');
                case '\u0649' -> out.append('\u064A');
                case '\u0629' -> out.append('\u0647');
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    /** Extracts the lowercase host of a website URL: protocol, {@code www.}, path, query and fragment are stripped. */
    public static String websiteHost(String url) {
        if (url == null) {
            return "";
        }
        String text = url.trim().toLowerCase(Locale.ROOT);
        if (text.isEmpty()) {
            return "";
        }
        text = PROTOCOL.matcher(text).replaceFirst("");
        int cut = text.length();
        for (char delimiter : new char[] { '/', '?', '#' }) {
            int index = text.indexOf(delimiter);
            if (index >= 0 && index < cut) {
                cut = index;
            }
        }
        text = text.substring(0, cut);
        if (text.startsWith("www.")) {
            text = text.substring(4);
        }
        while (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    private static boolean endsWith(List<String> tokens, List<String> sequence) {
        if (tokens.size() < sequence.size()) {
            return false;
        }
        int offset = tokens.size() - sequence.size();
        for (int i = 0; i < sequence.size(); i++) {
            if (!tokens.get(offset + i).equals(sequence.get(i))) {
                return false;
            }
        }
        return true;
    }
}
