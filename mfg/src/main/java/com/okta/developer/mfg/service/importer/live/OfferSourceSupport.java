package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.service.importer.SourceDescriptor;
import com.okta.developer.mfg.service.importer.SourceUrlPolicy;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Shared normalization helpers for the structured live offer adapters: stable source-prefixed offer keys,
 * source descriptors, URI/string cleanup, country filtering and deterministic keyword-based categories.
 */
public final class OfferSourceSupport {

    private static final Set<String> GCC_COUNTRIES = Set.of("sa", "ae", "kw", "qa", "bh", "om");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern ARABIC_DIACRITICS = Pattern.compile("[\\u064B-\\u0652\\u0640]");

    private static final List<CategoryRule> CATEGORY_RULES = List.of(
        new CategoryRule(
            OfferCategory.GROCERY,
            List.of(
                "grocery",
                "groceries",
                "supermarket",
                "hypermarket",
                "carrefour",
                "panda",
                "othaim",
                "lulu",
                "danube",
                "tamimi",
                "nesto",
                "bindawood",
                "ramez",
                "tamimi markets",
                "بقاله",
                "سوبرماركت",
                "هايبر",
                "كارفور",
                "بنده",
                "العثيم",
                "لولو",
                "الدانوب",
                "التميمي",
                "نستو",
                "بنداود",
                "رمز",
                "تموينات"
            )
        ),
        new CategoryRule(
            OfferCategory.DINING,
            List.of(
                "restaurant",
                "restaurants",
                "cafe",
                "coffee",
                "starbucks",
                "mcdonald",
                "mcdonalds",
                "kfc",
                "burger",
                "pizza",
                "dining",
                "food",
                "kitchen",
                "bakery",
                "shawarma",
                "grill",
                "مطعم",
                "مقاهي",
                "مقهى",
                "قهوه",
                "كافيه",
                "طعام",
                "وجبات",
                "بيتزا",
                "برجر",
                "مخبز"
            )
        ),
        new CategoryRule(
            OfferCategory.ENTERTAINMENT,
            List.of(
                "cinema",
                "movie",
                "movies",
                "theatre",
                "theater",
                "gaming",
                "game",
                "games",
                "entertainment",
                "concert",
                "amusement",
                "theme park",
                "سينما",
                "افلام",
                "ترفيه",
                "العاب",
                "مسرح",
                "ملاهي",
                "حفلات"
            )
        ),
        new CategoryRule(
            OfferCategory.TRAVEL,
            List.of(
                "travel",
                "hotel",
                "hotels",
                "flight",
                "flights",
                "airline",
                "airlines",
                "booking",
                "resort",
                "flynas",
                "flyadeal",
                "saudia",
                "emirates",
                "etihad",
                "tourism",
                "trip",
                "سفر",
                "فندق",
                "فنادق",
                "طيران",
                "حجز",
                "سياحه",
                "رحلات",
                "عمره"
            )
        ),
        new CategoryRule(
            OfferCategory.AUTOMOTIVE,
            List.of(
                "automotive",
                "car",
                "cars",
                "tire",
                "tires",
                "tyre",
                "tyres",
                "oil change",
                "garage",
                "petrol",
                "fuel",
                "gas station",
                "vehicle",
                "toyota",
                "nissan",
                "hyundai",
                "سياره",
                "سيارات",
                "اطارات",
                "زيوت",
                "بنزين",
                "وقود",
                "ورشه"
            )
        ),
        new CategoryRule(
            OfferCategory.TELECOM,
            List.of(
                "telecom",
                "mobile",
                "sim",
                "sim card",
                "data plan",
                "internet",
                "fiber",
                "stc",
                "mobily",
                "zain",
                "etisalat",
                "du",
                "اتصالات",
                "جوال",
                "موبايل",
                "شريحه",
                "انترنت",
                "بيانات",
                "موبايلي",
                "زين"
            )
        ),
        new CategoryRule(
            OfferCategory.EDUCATION,
            List.of(
                "education",
                "course",
                "courses",
                "school",
                "university",
                "learning",
                "training",
                "academy",
                "udemy",
                "coursera",
                "book",
                "books",
                "تعليم",
                "دوره",
                "دورات",
                "مدرسه",
                "جامعه",
                "تدريب",
                "كتب"
            )
        ),
        new CategoryRule(
            OfferCategory.FINANCE,
            List.of(
                "bank",
                "banking",
                "insurance",
                "loan",
                "finance",
                "credit card",
                "wallet",
                "invest",
                "بنك",
                "مصرف",
                "تمويل",
                "تامين",
                "استثمار",
                "بطاقه",
                "محفظه"
            )
        ),
        new CategoryRule(
            OfferCategory.HEALTH,
            List.of(
                "pharmacy",
                "health",
                "medical",
                "clinic",
                "hospital",
                "medicine",
                "doctor",
                "dentist",
                "dental",
                "صيدليه",
                "صحه",
                "طبي",
                "مستشفى",
                "عياده",
                "دواء",
                "علاج"
            )
        ),
        new CategoryRule(
            OfferCategory.BEAUTY,
            List.of(
                "beauty",
                "perfume",
                "perfumes",
                "fragrance",
                "makeup",
                "cosmetics",
                "salon",
                "skincare",
                "spa",
                "عطور",
                "عطر",
                "تجميل",
                "مكياج",
                "صالون",
                "عنايه"
            )
        ),
        new CategoryRule(
            OfferCategory.HOME,
            List.of(
                "furniture",
                "home",
                "ikea",
                "electronics",
                "appliance",
                "appliances",
                "decor",
                "kitchenware",
                "اثاث",
                "منزل",
                "المنزل",
                "الكترونيات",
                "اجهزه",
                "ديكور"
            )
        ),
        new CategoryRule(
            OfferCategory.FAMILY,
            List.of(
                "toys",
                "toy",
                "kids",
                "baby",
                "family",
                "children",
                "اطفال",
                "طفل",
                "عائله",
                "بيبي",
                "العاب اطفال"
            )
        ),
        new CategoryRule(
            OfferCategory.SERVICES,
            List.of(
                "service",
                "services",
                "cleaning",
                "maintenance",
                "laundry",
                "repair",
                "delivery",
                "خدمات",
                "تنظيف",
                "صيانه",
                "توصيل",
                "مغسله"
            )
        ),
        new CategoryRule(
            OfferCategory.SHOPPING,
            List.of(
                "shopping",
                "fashion",
                "clothing",
                "clothes",
                "apparel",
                "shoes",
                "store",
                "amazon",
                "noon",
                "namshi",
                "extra",
                "jarir",
                "marketplace",
                "تسوق",
                "ملابس",
                "ازياء",
                "احذيه",
                "متجر",
                "امازون",
                "نون",
                "نمشي"
            )
        )
    );

    private OfferSourceSupport() {}

    /**
     * Stable source-prefixed offer key: lowercase source id with underscores as hyphens, a colon, then the first
     * 24 hex characters of the SHA-256 of the upstream id (or page URL when no id exists).
     */
    public static String stableOfferKey(String sourceId, String upstreamId) {
        String prefix = sourceId == null ? "" : sourceId.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        String input = upstreamId == null ? "" : upstreamId;
        return prefix + ":" + sha256Hex(input).substring(0, 24);
    }

    public static SourceDescriptor descriptor(
        String sourceId,
        String displayName,
        String defaultLicense,
        SourceConfig config,
        int defaultPriority
    ) {
        String license = config != null && hasText(config.getLicense()) ? config.getLicense().trim() : defaultLicense;
        URI attributionUrl = config == null ? null : uri(config.getAttributionUrl()).orElse(null);
        int priority = config != null && config.getPriority() > 0 ? config.getPriority() : defaultPriority;
        return new SourceDescriptor(sourceId, displayName, license, attributionUrl, priority);
    }

    public static Optional<URI> uri(String raw) {
        if (!hasText(raw)) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(raw.trim());
            return uri.getScheme() == null ? Optional.empty() : Optional.of(uri);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() <= max) {
            return trimmed;
        }
        int end = Math.max(0, max);
        if (end > 0 && Character.isHighSurrogate(trimmed.charAt(end - 1))) {
            end--;
        }
        return trimmed.substring(0, end).stripTrailing();
    }

    public static String stripHtml(String value) {
        if (value == null) {
            return null;
        }
        String text = HTML_TAG.matcher(value).replaceAll(" ");
        text = text
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace('\u00A0', ' ')
            .trim();
        return text.isEmpty() ? null : text;
    }

    public static String plain(String value) {
        String text = stripHtml(value);
        if (text == null) {
            return null;
        }
        String collapsed = WHITESPACE.matcher(text).replaceAll(" ").trim();
        return collapsed.isEmpty() ? null : collapsed;
    }

    public static OfferCategory classifyCategory(String... texts) {
        StringBuilder joined = new StringBuilder();
        if (texts != null) {
            for (String text : texts) {
                if (text != null && !text.isBlank()) {
                    joined.append(' ').append(text.toLowerCase(Locale.ROOT));
                }
            }
        }
        String haystack = joined.toString();
        for (CategoryRule rule : CATEGORY_RULES) {
            for (String keyword : rule.keywords()) {
                if (matchesKeyword(haystack, keyword)) {
                    return rule.category();
                }
            }
        }
        return OfferCategory.SHOPPING;
    }

    public static String normalizeCountry(String raw) {
        return gccCountry(raw).orElse(null);
    }

    public static Optional<String> gccCountry(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String code = raw.trim().toLowerCase(Locale.ROOT);
        return GCC_COUNTRIES.contains(code) ? Optional.of(code.toUpperCase(Locale.ROOT)) : Optional.empty();
    }

    public static boolean isSpecificSourceUrl(URI url) {
        return SourceUrlPolicy.isSpecificOfferPage(url);
    }

    public static String slug(String value) {
        if (value == null) {
            return null;
        }
        String lower = value.trim().toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) {
            return null;
        }
        String slug = NON_ALNUM.matcher(lower).replaceAll("-");
        slug = slug.replaceAll("^-+", "").replaceAll("-+$", "");
        return slug.isEmpty() ? null : slug;
    }

    private static boolean matchesKeyword(String haystack, String keyword) {
        String lowerKeyword = keyword.toLowerCase(Locale.ROOT);
        if (isAscii(lowerKeyword)) {
            int from = 0;
            int index = haystack.indexOf(lowerKeyword, from);
            while (index >= 0) {
                boolean startBoundary = index == 0 || !isAsciiAlnum(haystack.charAt(index - 1));
                int end = index + lowerKeyword.length();
                boolean endBoundary = end >= haystack.length() || !isAsciiAlnum(haystack.charAt(end));
                if (startBoundary && endBoundary) {
                    return true;
                }
                index = haystack.indexOf(lowerKeyword, index + 1);
            }
            return false;
        }
        return normalizeArabic(haystack).contains(normalizeArabic(lowerKeyword));
    }

    private static String normalizeArabic(String text) {
        String stripped = ARABIC_DIACRITICS.matcher(text).replaceAll("");
        return stripped
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي');
    }

    private static boolean isAscii(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) > 0x7F) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAsciiAlnum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }

    private record CategoryRule(OfferCategory category, List<String> keywords) {}
}
