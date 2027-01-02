package com.okta.developer.mfg.service.weekend;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.OfferCategoryTerm;
import com.okta.developer.mfg.repository.OfferSummary;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The five weekend-family-mode v1 categories and their mapping from the live taxonomy.
 *
 * <p>Taxonomy mapping (DOMAIN codes from the v1 catalogue):
 * <ul>
 *   <li>{@code DINING} -> {@code food_drink.dining}, {@code food_drink.cafe}</li>
 *   <li>{@code KIDS} -> {@code education_family.kids_activities}, {@code education_family.family_services},
 *       {@code shopping.kids_products}</li>
 *   <li>{@code CINEMA} -> {@code entertainment.cinema}</li>
 *   <li>{@code SHOPPING} -> the {@code shopping} subtree (an offer tagged {@code shopping.fashion},
 *       {@code shopping.general} and any other {@code shopping.*} term matches)</li>
 *   <li>{@code PARKS} -> {@code entertainment.attractions} (closest existing catalogue term; the v1 taxonomy has no
 *       dedicated park slug, so parks, theme parks, zoos and museums are classified as attractions)</li>
 * </ul>
 *
 * <p>Classification is deterministic: the first category in declaration order whose taxonomy terms match wins, so a
 * {@code shopping.kids_products} offer is a KIDS stop rather than a SHOPPING stop. When the offer carries no taxonomy
 * terms at all (for example while the taxonomy flag is off), classification falls back to the legacy
 * {@link OfferCategory}: DINING -> DINING, SHOPPING -> SHOPPING, FAMILY/EDUCATION -> KIDS, ENTERTAINMENT -> PARKS when
 * the text names a park/attraction else CINEMA. Groceries, automotive, car wash and every other legacy category are
 * excluded from v1. Offers with taxonomy terms but no weekend match are unclassified.
 */
public enum WeekendCategory {
    DINING("food_drink.dining", "food_drink.cafe"),
    KIDS("education_family.kids_activities", "education_family.family_services", "shopping.kids_products"),
    CINEMA("entertainment.cinema"),
    SHOPPING("shopping.general"),
    PARKS("entertainment.attractions");

    /** Tokens explicitly excluded from v1; requested as categories they are a 400, not a missing category. */
    public static final Set<String> UNSUPPORTED_V1_TOKENS = Set.of("CAR_WASH", "CARWASH", "GROCERIES", "GROCERY");

    private static final List<String> PARK_KEYWORDS = List.of(
        "park",
        "theme park",
        "water park",
        "amusement",
        "museum",
        "zoo",
        "attraction",
        "متنزه",
        "حديقة",
        "ملاهي",
        "متحف"
    );

    private final List<String> taxonomyCodes;

    WeekendCategory(String... taxonomyCodes) {
        this.taxonomyCodes = List.of(taxonomyCodes);
    }

    public List<String> taxonomyCodes() {
        return taxonomyCodes;
    }

    /** Whether a stored taxonomy DOMAIN code belongs to this weekend category. */
    public boolean matchesTaxonomyCode(String code) {
        if (code == null || code.isBlank()) {
            return false;
        }
        String normalized = code.trim().toLowerCase(Locale.ROOT);
        if (this == SHOPPING) {
            return normalized.equals("shopping.general") || normalized.startsWith("shopping.");
        }
        return taxonomyCodes.contains(normalized);
    }

    /** The requested categories in canonical order. */
    public static List<WeekendCategory> all() {
        return List.of(values());
    }

    /** Classifies one live offer into a weekend category, or empty when it is not a v1 weekend category. */
    public static Optional<WeekendCategory> classify(OfferSummary offer) {
        if (offer == null) {
            return Optional.empty();
        }
        List<String> termCodes = taxonomyCodes(offer);
        if (!termCodes.isEmpty()) {
            for (WeekendCategory category : values()) {
                for (String code : termCodes) {
                    if (category.matchesTaxonomyCode(code)) {
                        return Optional.of(category);
                    }
                }
            }
            return Optional.empty();
        }
        return fromLegacyCategory(offer);
    }

    private static List<String> taxonomyCodes(OfferSummary offer) {
        List<String> codes = new ArrayList<>();
        if (offer.categoryTerms() != null) {
            for (OfferCategoryTerm term : offer.categoryTerms()) {
                if (term != null && term.code() != null && !term.code().isBlank()) {
                    codes.add(term.code());
                }
            }
        }
        if (offer.categoryPaths() != null) {
            for (List<String> path : offer.categoryPaths()) {
                if (path == null) {
                    continue;
                }
                for (String code : path) {
                    if (code != null && !code.isBlank()) {
                        codes.add(code);
                    }
                }
            }
        }
        return codes;
    }

    private static Optional<WeekendCategory> fromLegacyCategory(OfferSummary offer) {
        OfferCategory legacy = offer.category();
        if (legacy == null) {
            return Optional.empty();
        }
        return switch (legacy) {
            case DINING -> Optional.of(DINING);
            case SHOPPING -> Optional.of(SHOPPING);
            case FAMILY, EDUCATION -> Optional.of(KIDS);
            case ENTERTAINMENT -> Optional.of(looksLikePark(offer) ? PARKS : CINEMA);
            default -> Optional.empty();
        };
    }

    private static boolean looksLikePark(OfferSummary offer) {
        StringBuilder text = new StringBuilder();
        append(text, offer.titleEn());
        append(text, offer.titleAr());
        append(text, offer.summaryEn());
        append(text, offer.summaryAr());
        String normalized = text.toString().toLowerCase(Locale.ROOT);
        for (String keyword : PARK_KEYWORDS) {
            if (normalized.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static void append(StringBuilder builder, String value) {
        if (value != null && !value.isBlank()) {
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(value);
        }
    }
}
