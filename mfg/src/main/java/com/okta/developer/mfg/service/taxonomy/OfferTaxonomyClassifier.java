package com.okta.developer.mfg.service.taxonomy;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.repository.TaxonomyAssignment;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Weighted taxonomy v1 classifier. Instead of a first-match fallback, every signal contributes a score to each
 * candidate term and the highest scoring terms win: explicit source category ({@code merchantCategoryCode} and
 * {@code categoryText}) outranks the legacy {@link OfferCategory} default, which in turn is outranked by English and
 * Arabic title/summary lexicon evidence. Structured fields (eligibility, card/programme linkage, promo code, benefit
 * type) drive the multi-valued OFFER_TYPE dimension.
 *
 * <p>Output rules: at most 3 DOMAIN terms and at most 4 OFFER_TYPE terms, every kept term scores at least 0.55
 * except the fallback {@code other.general} (0.40), exactly one DOMAIN term is primary and all OFFER_TYPE rows are
 * non-primary. Duplicate codes are merged by maximum score and ties are broken by the v1 catalogue order.
 *
 * <p>The OFFER_TYPE fallback code is {@code other_offer} (controller ruling) because the v1 DOMAIN root
 * {@code other} already owns the {@code taxonomy_term.code} primary key.
 */
@Component
public class OfferTaxonomyClassifier {

    public static final int VERSION = 1;

    private static final String FALLBACK_DOMAIN = "other.general";
    private static final String FALLBACK_OFFER_TYPE = "other_offer";

    private static final double MIN_KEEP_SCORE = 0.55;
    private static final double SCORE_EXPLICIT_CATEGORY = 0.95;
    private static final double SCORE_CATEGORY_TEXT = 0.85;
    private static final double SCORE_TITLE = 0.80;
    private static final double SCORE_SUMMARY = 0.70;
    private static final double SCORE_LEGACY_CATEGORY = 0.60;
    private static final double SCORE_FALLBACK_DOMAIN = 0.40;
    private static final double SCORE_STRUCTURED_OFFER_TYPE = 0.95;
    private static final double SCORE_OFFER_TYPE_WORDING = 0.80;
    private static final double SCORE_OFFER_TYPE_OTHER = 0.90;
    private static final double SCORE_FALLBACK_OFFER_TYPE = 0.60;

    private static final int MAX_DOMAIN_TERMS = 3;
    private static final int MAX_OFFER_TYPE_TERMS = 4;

    private static final List<String> DOMAIN_ORDER = List.of(
        "food_drink",
        "food_drink.dining",
        "food_drink.cafe",
        "food_drink.bakery",
        "food_drink.grocery",
        "shopping",
        "shopping.fashion",
        "shopping.electronics",
        "shopping.marketplace",
        "shopping.home_goods",
        "shopping.kids_products",
        "shopping.general",
        "education_family",
        "education_family.schools",
        "education_family.classes",
        "education_family.kids_activities",
        "education_family.family_services",
        "automotive",
        "automotive.car_deals",
        "automotive.maintenance",
        "automotive.fuel",
        "automotive.general",
        "travel",
        "travel.flights",
        "travel.hotels",
        "travel.experiences",
        "travel.general",
        "health_beauty",
        "health_beauty.pharmacy",
        "health_beauty.fitness",
        "health_beauty.personal_care",
        "health_beauty.general",
        "entertainment",
        "entertainment.cinema",
        "entertainment.events",
        "entertainment.attractions",
        "entertainment.general",
        "telecom",
        "telecom.mobile",
        "telecom.internet",
        "telecom.bundles",
        "telecom.general",
        "finance",
        "finance.banking",
        "finance.cards",
        "finance.payments",
        "finance.general",
        "home_services",
        "home_services.home",
        "home_services.maintenance",
        "home_services.cleaning",
        "home_services.utilities",
        "home_services.general",
        "other",
        "other.general"
    );

    private static final List<String> OFFER_TYPE_ORDER = List.of(
        "card_offer",
        "membership",
        "coupon_code",
        "discount",
        "cashback",
        "free_delivery",
        "bogo",
        "free_item",
        "bundle",
        "upgrade",
        "trial",
        "points",
        "other_offer"
    );

    private static final Map<String, Integer> DOMAIN_ORDER_INDEX = indexOf(DOMAIN_ORDER);
    private static final Map<String, Integer> OFFER_TYPE_ORDER_INDEX = indexOf(OFFER_TYPE_ORDER);
    private static final Set<String> DOMAIN_CODES = Set.copyOf(DOMAIN_ORDER);
    private static final Map<String, List<String>> DOMAIN_KEYWORDS = buildDomainKeywords();
    private static final Map<String, List<String>> OFFER_TYPE_KEYWORDS = buildOfferTypeKeywords();
    private static final List<String> SHOPPING_EVIDENCE_KEYWORDS = DOMAIN_KEYWORDS.entrySet()
        .stream()
        .filter(entry -> entry.getKey().equals("shopping") || entry.getKey().startsWith("shopping."))
        .flatMap(entry -> entry.getValue().stream())
        .toList();
    private static final List<String> SCHOOL_KEYWORDS = normalizeAll(List.of("school", "schools", "مدرسة", "مدارس"));

    /** All inputs the classifier reads; every field may be null. */
    public record TaxonomyInput(
        OfferCategory category,
        OfferChannel channel,
        String titleEn,
        String titleAr,
        String summaryEn,
        String summaryAr,
        EligibilityKind eligibilityKind,
        boolean hasCardProduct,
        boolean hasProgramme,
        String promoCode,
        OfferBenefitType benefitType,
        String merchantCategoryCode,
        String categoryText
    ) {}

    /** Classifies with {@code derivedBy = "RULES"}, the value import-time recomputation records. */
    public List<TaxonomyAssignment> classify(TaxonomyInput input) {
        return classify(input, "RULES");
    }

    /**
     * Every taxonomy code the classifier can emit: the DOMAIN/OFFER_TYPE catalogue orders (used by legacy defaults,
     * explicit-category mapping, benefit mapping and fallback selection), every lexicon key and both fallback codes.
     * The schema guard test asserts all of them exist in the seeded {@code taxonomy_term} table.
     */
    public static Set<String> emittedCodes() {
        Set<String> codes = new LinkedHashSet<>(DOMAIN_ORDER);
        codes.addAll(OFFER_TYPE_ORDER);
        codes.addAll(DOMAIN_KEYWORDS.keySet());
        codes.addAll(OFFER_TYPE_KEYWORDS.keySet());
        codes.add(FALLBACK_DOMAIN);
        codes.add(FALLBACK_OFFER_TYPE);
        return Set.copyOf(codes);
    }

    /** Classifies the input and stamps every returned assignment with {@code derivedBy} and {@link #VERSION}. */
    public List<TaxonomyAssignment> classify(TaxonomyInput input, String derivedBy) {
        TaxonomyInput safe =
            input == null ? new TaxonomyInput(null, null, null, null, null, null, null, false, false, null, null, null, null) : input;

        String title = joinNormalized(safe.titleEn(), safe.titleAr());
        String summary = joinNormalized(safe.summaryEn(), safe.summaryAr());
        String categoryText = normalize(safe.categoryText());
        String merchantCategory = normalize(safe.merchantCategoryCode());
        String evidenceText = joinNormalized(title, summary, categoryText, merchantCategory);

        Map<String, Double> domainScores = new LinkedHashMap<>();
        addExplicitCategory(domainScores, safe.merchantCategoryCode(), merchantCategory);
        addCategoryText(domainScores, safe.categoryText(), categoryText);
        addLegacyCategory(domainScores, safe.category(), evidenceText);
        addLexiconMatches(domainScores, DOMAIN_KEYWORDS, title, SCORE_TITLE);
        addLexiconMatches(domainScores, DOMAIN_KEYWORDS, summary, SCORE_SUMMARY);

        List<Map.Entry<String, Double>> selectedDomains = select(domainScores, DOMAIN_ORDER_INDEX, MAX_DOMAIN_TERMS);

        Map<String, Double> offerTypeScores = new LinkedHashMap<>();
        if (safe.eligibilityKind() == EligibilityKind.CARD || safe.hasCardProduct()) {
            mergeScore(offerTypeScores, "card_offer", SCORE_STRUCTURED_OFFER_TYPE);
        }
        if (safe.eligibilityKind() == EligibilityKind.PROGRAMME || safe.hasProgramme()) {
            mergeScore(offerTypeScores, "membership", SCORE_STRUCTURED_OFFER_TYPE);
        }
        if (safe.promoCode() != null && !safe.promoCode().isBlank()) {
            mergeScore(offerTypeScores, "coupon_code", SCORE_STRUCTURED_OFFER_TYPE);
        }
        boolean benefitMapped = addBenefitType(offerTypeScores, safe.benefitType());
        addLexiconMatches(offerTypeScores, OFFER_TYPE_KEYWORDS, title, SCORE_OFFER_TYPE_WORDING);
        addLexiconMatches(offerTypeScores, OFFER_TYPE_KEYWORDS, summary, SCORE_SUMMARY);
        if (safe.benefitType() == OfferBenefitType.OTHER) {
            mergeScore(offerTypeScores, FALLBACK_OFFER_TYPE, SCORE_OFFER_TYPE_OTHER);
        } else if (!benefitMapped && offerTypeScores.isEmpty()) {
            mergeScore(offerTypeScores, FALLBACK_OFFER_TYPE, SCORE_FALLBACK_OFFER_TYPE);
        }

        List<Map.Entry<String, Double>> selectedOfferTypes = select(offerTypeScores, OFFER_TYPE_ORDER_INDEX, MAX_OFFER_TYPE_TERMS);

        List<TaxonomyAssignment> assignments = new ArrayList<>();
        if (selectedDomains.isEmpty()) {
            assignments.add(new TaxonomyAssignment(FALLBACK_DOMAIN, confidence(SCORE_FALLBACK_DOMAIN), derivedBy, VERSION, true));
        } else {
            for (int i = 0; i < selectedDomains.size(); i++) {
                Map.Entry<String, Double> entry = selectedDomains.get(i);
                assignments.add(new TaxonomyAssignment(entry.getKey(), confidence(entry.getValue()), derivedBy, VERSION, i == 0));
            }
        }
        for (Map.Entry<String, Double> entry : selectedOfferTypes) {
            assignments.add(new TaxonomyAssignment(entry.getKey(), confidence(entry.getValue()), derivedBy, VERSION, false));
        }
        return assignments;
    }

    private static void addExplicitCategory(Map<String, Double> scores, String rawCategoryCode, String normalizedCategory) {
        if (normalizedCategory.isEmpty()) {
            return;
        }
        String code = rawCategoryCode.trim().toLowerCase(Locale.ROOT);
        if (DOMAIN_CODES.contains(code)) {
            mergeScore(scores, code, SCORE_EXPLICIT_CATEGORY);
            return;
        }
        addLexiconMatches(scores, DOMAIN_KEYWORDS, normalizedCategory, SCORE_EXPLICIT_CATEGORY);
    }

    private static void addCategoryText(Map<String, Double> scores, String rawCategoryText, String normalizedCategoryText) {
        if (normalizedCategoryText.isEmpty()) {
            return;
        }
        if (rawCategoryText != null) {
            String code = rawCategoryText.trim().toLowerCase(Locale.ROOT);
            if (DOMAIN_CODES.contains(code)) {
                mergeScore(scores, code, SCORE_CATEGORY_TEXT);
                return;
            }
        }
        addLexiconMatches(scores, DOMAIN_KEYWORDS, normalizedCategoryText, SCORE_CATEGORY_TEXT);
    }

    private static void addLegacyCategory(Map<String, Double> scores, OfferCategory category, String evidenceText) {
        if (category == null) {
            return;
        }
        switch (category) {
            case DINING -> mergeScore(scores, "food_drink.dining", SCORE_LEGACY_CATEGORY);
            case GROCERY -> mergeScore(scores, "food_drink.grocery", SCORE_LEGACY_CATEGORY);
            case SHOPPING -> {
                if (containsAnyKeyword(evidenceText, SHOPPING_EVIDENCE_KEYWORDS)) {
                    mergeScore(scores, "shopping.general", SCORE_LEGACY_CATEGORY);
                }
            }
            case ENTERTAINMENT -> mergeScore(scores, "entertainment.general", SCORE_LEGACY_CATEGORY);
            case TRAVEL -> mergeScore(scores, "travel.general", SCORE_LEGACY_CATEGORY);
            case AUTOMOTIVE -> mergeScore(scores, "automotive.general", SCORE_LEGACY_CATEGORY);
            case TELECOM -> mergeScore(scores, "telecom.general", SCORE_LEGACY_CATEGORY);
            case EDUCATION -> mergeScore(
                scores,
                containsAnyKeyword(evidenceText, SCHOOL_KEYWORDS) ? "education_family.schools" : "education_family.classes",
                SCORE_LEGACY_CATEGORY
            );
            case FINANCE -> mergeScore(scores, "finance.general", SCORE_LEGACY_CATEGORY);
            case HEALTH -> mergeScore(scores, "health_beauty.general", SCORE_LEGACY_CATEGORY);
            case BEAUTY -> mergeScore(scores, "health_beauty.personal_care", SCORE_LEGACY_CATEGORY);
            case HOME -> mergeScore(scores, "home_services.home", SCORE_LEGACY_CATEGORY);
            case FAMILY -> mergeScore(scores, "education_family.family_services", SCORE_LEGACY_CATEGORY);
            case SERVICES -> mergeScore(scores, "home_services.general", SCORE_LEGACY_CATEGORY);
            case OTHER -> {
                // other.general is emitted as the low-confidence fallback only when nothing else scores.
            }
        }
    }

    private static boolean addBenefitType(Map<String, Double> scores, OfferBenefitType benefitType) {
        if (benefitType == null || benefitType == OfferBenefitType.OTHER) {
            return false;
        }
        String code = switch (benefitType) {
            case PERCENT, FIXED_AMOUNT, PROMO_PRICE -> "discount";
            case CASHBACK -> "cashback";
            case FREE_DELIVERY -> "free_delivery";
            case BOGO -> "bogo";
            case FREE_ITEM -> "free_item";
            case BUNDLE -> "bundle";
            case UPGRADE -> "upgrade";
            case TRIAL -> "trial";
            case POINTS -> "points";
            case OTHER -> FALLBACK_OFFER_TYPE;
        };
        mergeScore(scores, code, SCORE_STRUCTURED_OFFER_TYPE);
        return true;
    }

    private static void addLexiconMatches(
        Map<String, Double> scores,
        Map<String, List<String>> lexicon,
        String normalizedText,
        double score
    ) {
        if (normalizedText == null || normalizedText.isEmpty()) {
            return;
        }
        for (Map.Entry<String, List<String>> entry : lexicon.entrySet()) {
            if (containsAnyKeyword(normalizedText, entry.getValue())) {
                mergeScore(scores, entry.getKey(), score);
            }
        }
    }

    private static List<Map.Entry<String, Double>> select(Map<String, Double> scores, Map<String, Integer> order, int limit) {
        return scores
            .entrySet()
            .stream()
            .filter(entry -> entry.getValue() >= MIN_KEEP_SCORE)
            .sorted(
                Comparator.<Map.Entry<String, Double>>comparingDouble(Map.Entry::getValue)
                    .reversed()
                    .thenComparingInt(entry -> order.getOrDefault(entry.getKey(), Integer.MAX_VALUE))
                    .thenComparing(Map.Entry::getKey)
            )
            .limit(limit)
            .toList();
    }

    private static void mergeScore(Map<String, Double> scores, String termCode, double score) {
        scores.merge(termCode, score, Math::max);
    }

    private static BigDecimal confidence(double score) {
        return BigDecimal.valueOf(score).setScale(3, RoundingMode.HALF_UP);
    }

    private static Map<String, Integer> indexOf(List<String> codes) {
        Map<String, Integer> index = new LinkedHashMap<>();
        for (int i = 0; i < codes.size(); i++) {
            index.put(codes.get(i), i);
        }
        return index;
    }

    private static boolean containsAnyKeyword(String normalizedText, List<String> keywords) {
        if (normalizedText == null || normalizedText.isEmpty()) {
            return false;
        }
        for (String keyword : keywords) {
            if (containsKeyword(normalizedText, keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsKeyword(String normalizedText, String normalizedKeyword) {
        if (normalizedKeyword.isEmpty()) {
            return false;
        }
        if (isAscii(normalizedKeyword)) {
            return Pattern.compile("(?<![a-z0-9])" + Pattern.quote(normalizedKeyword) + "(?![a-z0-9])")
                .matcher(normalizedText)
                .find();
        }
        return normalizedText.contains(normalizedKeyword);
    }

    private static boolean isAscii(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 0x7F) {
                return false;
            }
        }
        return true;
    }

    /** Normalizes English case and Arabic diacritics, tatweel and letter variants before lexicon matching. */
    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            switch (c) {
                case
                    '\u0640',
                    '\u064B',
                    '\u064C',
                    '\u064D',
                    '\u064E',
                    '\u064F',
                    '\u0650',
                    '\u0651',
                    '\u0652',
                    '\u0653',
                    '\u0654',
                    '\u0655',
                    '\u0656',
                    '\u0657',
                    '\u0658',
                    '\u065F',
                    '\u0670' -> {
                    // strip tatweel and Arabic diacritics
                }
                case '\u0622', '\u0623', '\u0625', '\u0671' -> out.append('\u0627');
                case '\u0649', '\u0626' -> out.append('\u064A');
                case '\u0629' -> out.append('\u0647');
                case '\u0624' -> out.append('\u0648');
                default -> out.append(c);
            }
        }
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    private static String joinNormalized(String... parts) {
        StringBuilder joined = new StringBuilder();
        for (String part : parts) {
            String normalized = normalize(part);
            if (!normalized.isEmpty()) {
                if (!joined.isEmpty()) {
                    joined.append(' ');
                }
                joined.append(normalized);
            }
        }
        return joined.toString();
    }

    private static List<String> normalizeAll(List<String> keywords) {
        return keywords.stream().map(OfferTaxonomyClassifier::normalize).toList();
    }

    private static Map<String, List<String>> buildDomainKeywords() {
        Map<String, List<String>> keywords = new LinkedHashMap<>();
        keywords.put(
            "food_drink.dining",
            List.of(
                "restaurant",
                "restaurants",
                "dining",
                "dine",
                "burger",
                "burgers",
                "pizza",
                "grill",
                "steak",
                "مطعم",
                "مطاعم",
                "مطبخ",
                "وجبة",
                "وجبات"
            )
        );
        keywords.put("food_drink.cafe", List.of("cafe", "cafes", "coffee", "espresso", "latte", "مقهى", "مقاهي", "قهوة", "كافيه"));
        keywords.put("food_drink.bakery", List.of("bakery", "bakeries", "bread", "croissant", "cake", "مخبز", "مخابز", "خبز", "معجنات"));
        keywords.put(
            "food_drink.grocery",
            List.of(
                "grocery",
                "groceries",
                "supermarket",
                "supermarkets",
                "hypermarket",
                "minimarket",
                "بقالة",
                "سوبرماركت",
                "تموينات",
                "هايبر"
            )
        );
        keywords.put(
            "shopping.fashion",
            List.of("fashion", "clothing", "clothes", "apparel", "shoes", "footwear", "أزياء", "ملابس", "أحذية", "فاشن")
        );
        keywords.put(
            "shopping.electronics",
            List.of(
                "electronics",
                "electronic",
                "laptop",
                "laptops",
                "smartphone",
                "smartphones",
                "television",
                "tv",
                "headphone",
                "headphones",
                "إلكترونيات",
                "الكترونيات",
                "جوال",
                "جوالات"
            )
        );
        keywords.put("shopping.marketplace", List.of("marketplace", "marketplaces", "online market", "سوق", "أسواق", "متجر إلكتروني"));
        keywords.put("shopping.home_goods", List.of("home goods", "furniture", "decor", "kitchenware", "أثاث", "مفروشات", "أدوات منزلية"));
        keywords.put("shopping.kids_products", List.of("kids", "toys", "baby products", "baby", "أطفال", "ألعاب", "مستلزمات أطفال"));
        keywords.put(
            "shopping.general",
            List.of("shopping", "shop", "shops", "mall", "malls", "retail", "outlet", "boutique", "store", "stores", "تسوق", "مول", "متاجر")
        );
        keywords.put("education_family.schools", List.of("school", "schools", "مدرسة", "مدارس"));
        keywords.put(
            "education_family.classes",
            List.of("class", "classes", "course", "courses", "training", "workshop", "دورة", "دورات", "تدريب", "دروس")
        );
        keywords.put(
            "education_family.kids_activities",
            List.of("kids activities", "kids activity", "nursery", "kindergarten", "daycare", "حضانة", "روضة", "أنشطة")
        );
        keywords.put(
            "education_family.family_services",
            List.of("family services", "childcare", "family", "families", "أسرية", "أسرة", "رعاية أسرية")
        );
        keywords.put("automotive.car_deals", List.of("car", "cars", "vehicle", "vehicles", "auto", "سيارة", "سيارات", "مركبات"));
        keywords.put(
            "automotive.maintenance",
            List.of("oil change", "car maintenance", "car service", "car repair", "صيانة سيارات", "تغيير زيت")
        );
        keywords.put("automotive.fuel", List.of("fuel", "petrol", "gasoline", "gas station", "بنزين", "وقود", "محطة وقود"));
        keywords.put("automotive.general", List.of("automotive", "automobiles", "سيارات عام"));
        keywords.put("travel.flights", List.of("flight", "flights", "airline", "airlines", "طيران", "رحلات جوية", "تذاكر طيران"));
        keywords.put("travel.hotels", List.of("hotel", "hotels", "resort", "resorts", "فندق", "فنادق", "منتجعات"));
        keywords.put(
            "travel.experiences",
            List.of("experiences", "tour", "tours", "tickets", "attraction tickets", "تجارب", "جولات", "فعاليات سياحية")
        );
        keywords.put("travel.general", List.of("travel", "trip", "trips", "tourism", "holiday", "holidays", "سفر", "سياحة", "رحلات"));
        keywords.put(
            "health_beauty.pharmacy",
            List.of("pharmacy", "pharmacies", "pharma", "medicine", "prescription", "صيدلية", "صيدليات", "دواء")
        );
        keywords.put("health_beauty.fitness", List.of("fitness", "gym", "gyms", "workout", "yoga", "لياقة", "رياضة", "نادي رياضي"));
        keywords.put(
            "health_beauty.personal_care",
            List.of(
                "beauty",
                "salon",
                "salons",
                "spa",
                "skincare",
                "cosmetics",
                "haircut",
                "barber",
                "تجميل",
                "صالون",
                "عناية شخصية",
                "عطور"
            )
        );
        keywords.put(
            "health_beauty.general",
            List.of("health", "clinic", "clinics", "medical", "doctor", "hospital", "صحة", "عيادة", "عيادات", "طبي", "مستشفى")
        );
        keywords.put("entertainment.cinema", List.of("cinema", "cinemas", "movie", "movies", "film", "films", "سينما", "أفلام", "فيلم"));
        keywords.put(
            "entertainment.events",
            List.of("event", "events", "festival", "festivals", "concert", "concerts", "فعاليات", "مهرجان", "مهرجانات", "حفلات")
        );
        keywords.put(
            "entertainment.attractions",
            List.of("attraction", "attractions", "theme park", "water park", "museum", "zoo", "منتزه", "ملاهي", "متحف", "حديقة حيوانات")
        );
        keywords.put("entertainment.general", List.of("entertainment", "ترفيه", "تسلية"));
        keywords.put(
            "telecom.mobile",
            List.of("mobile", "mobile plan", "sim", "sim card", "cellular", "prepaid", "موبايل", "اتصالات", "شريحة")
        );
        keywords.put("telecom.internet", List.of("internet", "broadband", "fiber", "fibre", "wifi", "dsl", "إنترنت", "انترنت"));
        keywords.put("telecom.bundles", List.of("telecom bundle", "data bundle", "باقة اتصالات", "باقات اتصالات"));
        keywords.put("telecom.general", List.of("telecom", "telecommunications", "اتصالات عامة", "اتصالات"));
        keywords.put(
            "finance.banking",
            List.of("banking", "bank account", "bank", "banks", "savings account", "checking account", "حساب بنكي", "خدمات مصرفية", "مصرف")
        );
        keywords.put("finance.cards", List.of("credit card", "debit card", "bank card", "بطاقة ائتمان", "بطاقات", "بطاقة بنكية"));
        keywords.put("finance.payments", List.of("payment", "payments", "transfer", "transfers", "wallet", "مدفوعات", "تحويل", "محفظة"));
        keywords.put("finance.general", List.of("finance", "financing", "loan", "loans", "installment", "تمويل", "أقساط", "مالية"));
        keywords.put("home_services.home", List.of("home", "homes", "household", "منزل", "منازل", "منزلي"));
        keywords.put(
            "home_services.maintenance",
            List.of("home maintenance", "plumbing", "electrician", "handyman", "صيانة منزلية", "سباكة", "كهربائي")
        );
        keywords.put("home_services.cleaning", List.of("cleaning", "cleaning service", "housekeeping", "maid", "تنظيف"));
        keywords.put("home_services.utilities", List.of("utilities", "electricity", "water bill", "gas bill", "كهرباء", "فواتير", "مرافق"));
        keywords.put("home_services.general", List.of("home services", "home service", "services", "خدمات", "خدمات منزلية"));
        Map<String, List<String>> normalized = new LinkedHashMap<>();
        keywords.forEach((code, words) -> normalized.put(code, normalizeAll(words)));
        return normalized;
    }

    private static Map<String, List<String>> buildOfferTypeKeywords() {
        Map<String, List<String>> keywords = new LinkedHashMap<>();
        keywords.put(
            "card_offer",
            List.of("card offer", "card offers", "credit card offer", "bank card offer", "exclusive card", "عرض بطاقة", "عروض البطاقات")
        );
        keywords.put(
            "membership",
            List.of("membership", "memberships", "member", "members", "subscribe", "subscription", "عضوية", "اشتراك")
        );
        keywords.put("coupon_code", List.of("coupon code", "promo code", "voucher code", "كود خصم", "رمز خصم", "كوبون"));
        keywords.put("discount", List.of("discount", "discounts", "off", "save", "price drop", "خصم", "تخفيض", "تخفيضات"));
        keywords.put("cashback", List.of("cashback", "cash back", "cash-back", "استرداد نقدي", "كاش باك", "استرداد"));
        keywords.put("free_delivery", List.of("free delivery", "free shipping", "توصيل مجاني", "توصيل مجانا"));
        keywords.put("bogo", List.of("buy one get one", "bogo", "2 for 1", "اشتر واحد واحصل على واحد", "واحد بواحد"));
        keywords.put("free_item", List.of("free item", "free gift", "freebie", "هدية مجانية", "منتج مجاني"));
        keywords.put("bundle", List.of("bundle", "bundles", "combo", "حزمة", "عرض مجمع"));
        keywords.put("upgrade", List.of("upgrade", "upgrades", "ترقية"));
        keywords.put("trial", List.of("trial", "free trial", "تجربة مجانية", "فترة تجريبية"));
        keywords.put("points", List.of("points", "reward points", "loyalty points", "نقاط", "نقاط مكافآت"));
        Map<String, List<String>> normalized = new LinkedHashMap<>();
        keywords.forEach((code, words) -> normalized.put(code, normalizeAll(words)));
        return normalized;
    }
}
