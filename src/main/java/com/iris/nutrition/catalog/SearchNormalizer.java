package com.iris.nutrition.catalog;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Folds common romanisation variants of Indian food names onto one spelling,
 * so "daal", "dhal" and "dal" (or "paneer"/"panir", "chawal"/"chaval") match
 * exactly instead of relying on fuzzy matching. Applied to both the stored
 * {@code search_text} and the query.
 */
public final class SearchNormalizer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_WORD = Pattern.compile("[^a-z0-9]+");

    /**
     * Everyday names people type for foods that datasets name differently.
     * Keys and values are already normalised. When a food's name contains a key,
     * the values are added to its indexed text (never to the visible name).
     */
    private static final Map<String, List<String>> SYNONYMS = Map.ofEntries(
            Map.entry("boiled rice", List.of("plain rice", "steamed rice", "chaval")),
            Map.entry("chapati", List.of("roti", "fulka", "fulka roti")),
            Map.entry("roti", List.of("chapati")),
            Map.entry("curd", List.of("dahi", "yogurt", "yoghurt")),
            Map.entry("dahi", List.of("curd", "yogurt")),
            Map.entry("panir", List.of("cottage cheese")),
            Map.entry("ladies finger", List.of("bindi", "okra")),
            Map.entry("bindi", List.of("okra", "ladies finger")),
            Map.entry("brinjal", List.of("baingan", "eggplant", "aubergine")),
            Map.entry("baingan", List.of("brinjal", "eggplant")),
            Map.entry("chickpea", List.of("chana", "chole")),
            Map.entry("chole", List.of("chickpea", "chana masala")),
            Map.entry("kidney bean", List.of("rajma")),
            Map.entry("garam chai", List.of("tea", "masala chai", "chai")),
            Map.entry("potato", List.of("alu")),
            Map.entry("alu", List.of("potato"))
    );

    private SearchNormalizer() { }

    /** Normalised text plus synonyms for the names it contains; what gets indexed. */
    public static String indexText(String text) {
        String base = normalize(text);
        Set<String> extra = new LinkedHashSet<>();
        for (var e : SYNONYMS.entrySet()) {
            if (base.contains(e.getKey())) extra.addAll(e.getValue());
        }
        extra.removeIf(base::contains);
        return extra.isEmpty() ? base : base + " " + String.join(" ", extra);
    }

    public static String normalize(String text) {
        if (text == null) return "";
        String s = Normalizer.normalize(text, Normalizer.Form.NFD);
        s = DIACRITICS.matcher(s).replaceAll("").toLowerCase();
        s = NON_WORD.matcher(s).replaceAll(" ").trim();
        // Order matters: aspirated consonants first, then long vowels.
        s = s.replace("dh", "d").replace("bh", "b").replace("kh", "k").replace("gh", "g")
                .replace("th", "t").replace("ph", "f").replace("jh", "j").replace("chh", "ch")
                .replace("w", "v")
                .replace("aa", "a").replace("ee", "i").replace("ii", "i").replace("oo", "u").replace("uu", "u");
        return s.replaceAll(" +", " ");
    }
}
