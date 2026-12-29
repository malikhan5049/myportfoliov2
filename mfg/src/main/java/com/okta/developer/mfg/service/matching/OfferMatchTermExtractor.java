package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.BrandAliasRow;
import com.okta.developer.mfg.repository.OfferBrandRow;
import com.okta.developer.mfg.repository.OfferMatchTermRow;
import com.okta.developer.mfg.util.BrandNormalizer;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Derives offer brand evidence and normalised match terms (BRAND, PRODUCT, KEYWORD) from offer text. */
public class OfferMatchTermExtractor {

    public static final Set<String> GENERIC_KEYWORDS = Set.of(
        "weekend", "family", "sale", "offer", "offers", "discount", "deal", "deals", "save",
        "خصم", "عرض", "عروض", "عائلة", "تخفيض"
    );

    private static final Set<String> NORMALIZED_GENERICS = GENERIC_KEYWORDS.stream()
        .map(BrandNormalizer::normalize)
        .collect(Collectors.toUnmodifiableSet());

    private static final Set<String> STOP_WORDS = Set.of(
        "and", "for", "with", "from", "this", "that", "your", "you", "all", "new", "now", "are", "was", "has",
        "have", "off", "on", "in", "at", "to", "of", "or", "by", "is", "it", "up", "our", "its", "can", "not", "but",
        "get", "per", "the", "an", "as", "be", "do", "no", "we", "us",
        "في", "على", "من", "إلى", "عن", "مع", "هذا", "هذه", "ذلك", "التي", "الذي", "كل", "أو"
    );

    public OfferDerivation extract(MatchDerivationInput input, List<BrandAliasRow> aliases) {
        List<BrandAliasRow> safeAliases = aliases == null ? List.of() : aliases;
        Candidate brand = input == null ? null : detectBrand(input, safeAliases);
        Map<String, OfferMatchTermRow> terms = new LinkedHashMap<>();
        if (brand != null) {
            String field = "TITLE".equals(brand.evidence()) ? "title_en" : "merchant_name";
            addTerm(terms, BrandNormalizer.normalize(brand.brandKey()), "BRAND", 100, field);
        }
        if (input != null) {
            addProductTerms(terms, "title_en", input.titleEn());
            addProductTerms(terms, "title_ar", input.titleAr());
            addProductTerms(terms, "summary_en", input.summaryEn());
            addProductTerms(terms, "summary_ar", input.summaryAr());
            addProductTerms(terms, "promo_code", input.promoCode());
            addKeywordTerms(terms, "title_en", input.titleEn());
            addKeywordTerms(terms, "summary_en", input.summaryEn());
            addKeywordTerms(terms, "title_ar", input.titleAr());
            addKeywordTerms(terms, "summary_ar", input.summaryAr());
        }
        List<OfferBrandRow> brands = brand == null
            ? List.of()
            : List.of(new OfferBrandRow(brand.brandKey(), brand.evidence(), brand.confidence()));
        return new OfferDerivation(brand == null ? null : brand.brandKey(), brands, List.copyOf(terms.values()));
    }

    private static void addProductTerms(Map<String, OfferMatchTermRow> terms, String field, String raw) {
        for (String token : tokens(raw)) {
            if (isMeaningfulProductToken(token)) {
                addTerm(terms, token, "PRODUCT", 80, field);
            }
        }
    }

    private static void addKeywordTerms(Map<String, OfferMatchTermRow> terms, String field, String raw) {
        for (String token : tokens(raw)) {
            if (NORMALIZED_GENERICS.contains(token)) {
                addTerm(terms, token, "KEYWORD", 20, field);
            }
        }
    }

    private static void addTerm(Map<String, OfferMatchTermRow> terms, String norm, String type, int weight, String field) {
        if (norm == null || norm.isEmpty()) {
            return;
        }
        terms.putIfAbsent(type + "|" + norm, new OfferMatchTermRow(norm, type, weight, field));
    }

    private static boolean isMeaningfulProductToken(String token) {
        if (token.isEmpty()) {
            return false;
        }
        boolean digitsOnly = token.chars().allMatch(Character::isDigit);
        if (digitsOnly) {
            return token.length() >= 2;
        }
        return token.length() >= 3 && !STOP_WORDS.contains(token) && !NORMALIZED_GENERICS.contains(token);
    }

    private static List<String> tokens(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String normalized = BrandNormalizer.normalize(raw);
        if (normalized.isEmpty()) {
            return List.of();
        }
        return List.of(normalized.split("\\s+"));
    }

    private static Candidate detectBrand(MatchDerivationInput input, List<BrandAliasRow> aliases) {
        List<String> merchantFields = List.of(
            normalizeOrEmpty(input.merchantNameEn()),
            normalizeOrEmpty(input.merchantNameAr()),
            normalizeOrEmpty(input.merchantSlug())
        );
        List<String> titleFields = List.of(normalizeOrEmpty(input.titleEn()), normalizeOrEmpty(input.titleAr()));
        Candidate best = null;
        for (BrandAliasRow alias : aliases) {
            if (alias == null || alias.brandKey() == null || alias.brandKey().isBlank() || alias.aliasNorm() == null) {
                continue;
            }
            String aliasNorm = alias.aliasNorm().trim();
            if (aliasNorm.isEmpty()) {
                continue;
            }
            List<String> aliasTokens = List.of(aliasNorm.split("\\s+"));
            Candidate candidate = null;
            for (String field : merchantFields) {
                if (field.isEmpty()) {
                    continue;
                }
                if (field.equals(aliasNorm)) {
                    candidate = better(candidate, new Candidate(alias.brandKey(), "MERCHANT", new BigDecimal("0.90"), alias.priority()));
                } else if (containsPhrase(List.of(field.split("\\s+")), aliasTokens)) {
                    candidate = better(candidate, new Candidate(alias.brandKey(), "ALIAS", new BigDecimal("0.80"), alias.priority()));
                }
            }
            for (String field : titleFields) {
                if (!field.isEmpty() && containsPhrase(List.of(field.split("\\s+")), aliasTokens)) {
                    candidate = better(candidate, new Candidate(alias.brandKey(), "TITLE", new BigDecimal("0.85"), alias.priority()));
                }
            }
            best = better(best, candidate);
        }
        return best;
    }

    private static String normalizeOrEmpty(String raw) {
        return raw == null ? "" : BrandNormalizer.normalize(raw);
    }

    private static boolean containsPhrase(List<String> fieldTokens, List<String> aliasTokens) {
        if (aliasTokens.isEmpty() || fieldTokens.size() < aliasTokens.size()) {
            return false;
        }
        for (int start = 0; start <= fieldTokens.size() - aliasTokens.size(); start++) {
            boolean matched = true;
            for (int i = 0; i < aliasTokens.size(); i++) {
                if (!fieldTokens.get(start + i).equals(aliasTokens.get(i))) {
                    matched = false;
                    break;
                }
            }
            if (matched) {
                return true;
            }
        }
        return false;
    }

    private static Candidate better(Candidate current, Candidate candidate) {
        if (candidate == null) {
            return current;
        }
        if (current == null) {
            return candidate;
        }
        int byConfidence = candidate.confidence().compareTo(current.confidence());
        if (byConfidence != 0) {
            return byConfidence > 0 ? candidate : current;
        }
        if (candidate.priority() != current.priority()) {
            return candidate.priority() < current.priority() ? candidate : current;
        }
        return candidate.brandKey().compareTo(current.brandKey()) < 0 ? candidate : current;
    }

    private record Candidate(String brandKey, String evidence, BigDecimal confidence, int priority) {}
}
