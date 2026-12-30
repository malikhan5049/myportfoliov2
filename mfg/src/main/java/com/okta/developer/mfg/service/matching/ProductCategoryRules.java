package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.util.BrandNormalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Maps normalised offer product terms to the taxonomy v1 category codes they are compatible with
 * (spec §7.4). Terms are normalised through {@link BrandNormalizer#normalize(String)} and tokenised; a match
 * accepts both the exact code and any descendant code.
 */
public final class ProductCategoryRules {

    private static final String FOOD_DRINK_GROCERY = "food_drink.grocery";
    private static final String FOOD_DRINK_DINING = "food_drink.dining";
    private static final String FOOD_DRINK_CAFE = "food_drink.cafe";
    private static final String SHOPPING_MARKETPLACE = "shopping.marketplace";
    private static final String SHOPPING_ELECTRONICS = "shopping.electronics";
    private static final String SHOPPING_KIDS_PRODUCTS = "shopping.kids_products";
    private static final String EDUCATION_FAMILY_SCHOOLS = "education_family.schools";
    private static final String AUTOMOTIVE_MAINTENANCE = "automotive.maintenance";

    private static final Set<String> GROCERY = Set.of(FOOD_DRINK_GROCERY, SHOPPING_MARKETPLACE);
    private static final Set<String> DINING_OR_CAFE = Set.of(FOOD_DRINK_DINING, FOOD_DRINK_CAFE);
    private static final Set<String> COFFEE = Set.of(FOOD_DRINK_GROCERY, SHOPPING_MARKETPLACE, FOOD_DRINK_DINING, FOOD_DRINK_CAFE);
    private static final Set<String> ELECTRONICS = Set.of(SHOPPING_ELECTRONICS);
    private static final Set<String> EDUCATION = Set.of(EDUCATION_FAMILY_SCHOOLS, SHOPPING_KIDS_PRODUCTS);
    private static final Set<String> AUTOMOTIVE = Set.of(AUTOMOTIVE_MAINTENANCE);

    private static final Map<String, Set<String>> TOKEN_CATEGORIES = Map.ofEntries(
        Map.entry("milk", GROCERY),
        Map.entry("rice", GROCERY),
        Map.entry("groceries", GROCERY),
        Map.entry("grocery", GROCERY),
        Map.entry("coffee", COFFEE),
        Map.entry("iphone", ELECTRONICS),
        Map.entry("laptop", ELECTRONICS),
        Map.entry("headphones", ELECTRONICS),
        Map.entry("burger", DINING_OR_CAFE),
        Map.entry("pizza", DINING_OR_CAFE),
        Map.entry("school", EDUCATION),
        Map.entry("supplies", EDUCATION),
        Map.entry("tyres", AUTOMOTIVE),
        Map.entry("tyre", AUTOMOTIVE),
        Map.entry("tires", AUTOMOTIVE),
        Map.entry("tire", AUTOMOTIVE),
        Map.entry("car", AUTOMOTIVE),
        Map.entry("cars", AUTOMOTIVE),
        Map.entry("brake", AUTOMOTIVE),
        Map.entry("brakes", AUTOMOTIVE)
    );

    /**
     * Multi-token phrases that disambiguate otherwise ambiguous words such as "oil" and "accessories".
     * Bare "oil" and "accessories" are deliberately not tokens: they appear in grocery and electronics offers.
     */
    private static final Map<String, Set<String>> PHRASE_CATEGORIES = Map.ofEntries(
        Map.entry("olive oil", GROCERY),
        Map.entry("cooking oil", GROCERY),
        Map.entry("engine oil", AUTOMOTIVE),
        Map.entry("motor oil", AUTOMOTIVE),
        Map.entry("oil change", AUTOMOTIVE),
        Map.entry("car accessories", AUTOMOTIVE),
        Map.entry("auto accessories", AUTOMOTIVE),
        Map.entry("vehicle accessories", AUTOMOTIVE),
        Map.entry("phone accessories", ELECTRONICS),
        Map.entry("mobile accessories", ELECTRONICS)
    );

    private ProductCategoryRules() {}

    /** True when a place in {@code categoryCode} (or a descendant of it) can satisfy the normalised product term. */
    public static boolean compatible(String termNorm, String categoryCode) {
        if (termNorm == null || categoryCode == null) {
            return false;
        }
        String category = categoryCode.trim().toLowerCase(Locale.ROOT);
        if (category.isEmpty()) {
            return false;
        }
        String normalized = BrandNormalizer.normalize(termNorm);
        if (normalized.isEmpty()) {
            return false;
        }
        String[] tokens = normalized.split("\\s+");
        for (Map.Entry<String, Set<String>> phrase : PHRASE_CATEGORIES.entrySet()) {
            if (containsPhrase(tokens, phrase.getKey()) && matchesCategory(phrase.getValue(), category)) {
                return true;
            }
        }
        for (String token : tokens) {
            if (matchesCategory(TOKEN_CATEGORIES.getOrDefault(token, Set.of()), category)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsPhrase(String[] tokens, String phrase) {
        String[] phraseTokens = phrase.split("\\s+");
        if (phraseTokens.length > tokens.length) {
            return false;
        }
        for (int start = 0; start <= tokens.length - phraseTokens.length; start++) {
            boolean match = true;
            for (int offset = 0; offset < phraseTokens.length; offset++) {
                if (!tokens[start + offset].equals(phraseTokens[offset])) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesCategory(Set<String> codes, String category) {
        for (String code : codes) {
            if (category.equals(code) || category.startsWith(code + ".")) {
                return true;
            }
        }
        return false;
    }
}
