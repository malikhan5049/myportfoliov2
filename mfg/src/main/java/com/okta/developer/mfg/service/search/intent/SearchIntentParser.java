package com.okta.developer.mfg.service.search.intent;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Deterministic natural-language search intent parser for English and basic Arabic phrases.
 *
 * <p>Extracts offer categories from synonyms, an optional price range, an optional location (Saudi city names or an
 * explicit {@code lat,lon} pair) and an optional radius, then cleans the remaining meaningful tokens into
 * {@code keywords}. No network or database access is performed - the same text always maps to the same intent.
 *
 * <p>Budget phrases: explicit bounds such as {@code under 50}, {@code below SAR 100}, {@code less than 200},
 * {@code max 80}, {@code budget 100} (and Arabic equivalents like {@code أقل من 50}, {@code تحت 100},
 * {@code حتى 50}) become a {@code maxPrice}; {@code over/above/from X} becomes a {@code minPrice}. Qualities such as
 * {@code cheap}, {@code affordable} or {@code رخيص} without a number map to the documented default maximum price of
 * {@value #CHEAP_DEFAULT_MAX_PRICE} SAR.
 *
 * <p>Radius phrases are clamped to 1,000-50,000 metres. A bare {@code radius N} (no unit) is interpreted as kilometres.
 */
@Component
public class SearchIntentParser {

    /** Default maximum price applied when a phrase says "cheap"/"affordable"/"رخيص" without a number. */
    public static final BigDecimal CHEAP_DEFAULT_MAX_PRICE = new BigDecimal("100");

    private static final int MIN_RADIUS_METRES = 1_000;
    private static final int MAX_RADIUS_METRES = 50_000;

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    private static final Pattern COORDINATES = Pattern.compile("(?<!\\d)(-?\\d{1,2}\\.\\d+)\\s*,\\s*(-?\\d{1,3}\\.\\d+)(?!\\d)");

    private static final Pattern RADIUS_WITH_UNIT = Pattern.compile(
        "\\b(?:within\\s+)?(?:radius\\s*(?:of\\s*)?)?(\\d+(?:\\.\\d+)?)\\s*(km|kilometers?|kilometres?|m|meters?|metres?)\\b",
        FLAGS
    );

    private static final Pattern RADIUS_BARE = Pattern.compile(
        "\\bradius\\s*(?:of\\s*)?(\\d+(?:\\.\\d+)?)(?:\\s*(km|kilometers?|kilometres?|m|meters?|metres?))?\\b",
        FLAGS
    );

    private static final Pattern ARABIC_RADIUS_PREFIX = Pattern.compile(
        "(?:خلال|في\\s+نطاق|نطاق|مسافة)\\s*(\\d+(?:\\.\\d+)?)\\s*(كم|كيلومتر|كيلو|متر|م)?"
    );

    private static final Pattern ARABIC_RADIUS_UNIT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(كم|كيلومتر|كيلو|متر)");

    private static final Pattern MAX_PRICE_EN = Pattern.compile(
        "\\b(?:under|below|less\\s+than|up\\s+to|at\\s+most|max(?:imum)?|budget(?:\\s+of)?)\\s*(?:sar|sr|riyals?|ريال|ر\\.?س|\\$)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:sar|sr|riyals?|ريال|ر\\.?س)?\\b",
        FLAGS
    );

    private static final Pattern MIN_PRICE_EN = Pattern.compile(
        "\\b(?:over|above|more\\s+than|at\\s+least|min(?:imum)?|from)\\s*(?:sar|sr|riyals?|ريال|ر\\.?س|\\$)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:sar|sr|riyals?|ريال|ر\\.?س)?\\b",
        FLAGS
    );

    private static final Pattern MAX_PRICE_AR = Pattern.compile(
        "(?:أقل\\s+من|اقل\\s+من|تحت|حتى|بحد\\s+أقصى|الحد\\s+الأقصى|بميزانية|ميزانية|أرخص\\s+من|ارخص\\s+من)\\s*(?:ريال|ر\\.?س)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:ريال|ر\\.?س)?"
    );

    private static final Pattern MIN_PRICE_AR = Pattern.compile(
        "(?:أكثر\\s+من|اكثر\\s+من|فوق|أعلى\\s+من|اعلى\\s+من)\\s*(?:ريال|ر\\.?س)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:ريال|ر\\.?س)?"
    );

    private static final Pattern CHEAP = Pattern.compile(
        "\\b(?:cheap|affordable|inexpensive|budget-friendly|low\\s+cost)\\b|رخيص(?:ة)?|اقتصادي(?:ة)?",
        FLAGS
    );

    private static final Map<OfferCategory, List<String>> CATEGORY_SYNONYMS = categorySynonyms();
    private static final List<City> CITIES = cities();

    private static final Set<String> STOPWORDS = Set.of(
        "a",
        "an",
        "the",
        "for",
        "in",
        "near",
        "me",
        "offers",
        "offer",
        "deals",
        "deal",
        "of",
        "to",
        "at",
        "and",
        "or",
        "with",
        "on",
        "some",
        "find",
        "show",
        "search",
        "please",
        "around",
        "nearby",
        "close",
        "best",
        "good",
        "i",
        "want",
        "need",
        "is",
        "are",
        "my",
        "everything",
        "all",
        "في",
        "من",
        "على",
        "إلى",
        "الى",
        "عن",
        "قرب",
        "بالقرب",
        "لي",
        "أرني",
        "ارني",
        "عروض",
        "عرض",
        "تخفيضات",
        "خصومات",
        "أفضل",
        "افضل",
        "أبحث",
        "ابحث",
        "أريد",
        "اريد",
        "هل",
        "يوجد",
        "ما",
        "هي",
        "هو",
        "و",
        "أو",
        "او",
        "مع",
        "كل"
    );

    /** Parses free text into a {@link SearchIntent}. Null or blank text yields an empty intent. */
    public SearchIntent parse(String text) {
        if (text == null || text.isBlank()) {
            return new SearchIntent(Set.of(), null, null, null, null, null, null, null);
        }

        String original = text.trim();
        String work = original;

        Double latitude = null;
        Double longitude = null;
        String countryCode = null;

        // 1. Explicit lat,lon pair (requires decimals to avoid matching budget number pairs).
        Matcher coordMatcher = COORDINATES.matcher(work);
        if (coordMatcher.find()) {
            double lat = Double.parseDouble(coordMatcher.group(1));
            double lon = Double.parseDouble(coordMatcher.group(2));
            if (lat >= -90.0 && lat <= 90.0 && lon >= -180.0 && lon <= 180.0) {
                latitude = lat;
                longitude = lon;
                work = work.substring(0, coordMatcher.start()) + " " + work.substring(coordMatcher.end());
            }
        }

        // 2. Saudi city names (English and Arabic).
        if (latitude == null) {
            CityMatch city = findCity(work);
            if (city != null) {
                latitude = city.city().latitude();
                longitude = city.city().longitude();
                countryCode = "SA";
                work = removeLiteralName(work, city.matchedName());
            }
        }

        // 3. Radius (English + Arabic).
        Integer radiusMetres = null;
        RadiusMatch radius = extractRadius(work);
        if (radius != null) {
            radiusMetres = radius.metres();
            work = radius.remaining();
        }

        // 4. Budget (English + Arabic), numeric then qualitative.
        BigDecimal maxPrice = null;
        BigDecimal minPrice = null;

        Extract maxEn = extractFirst(work, MAX_PRICE_EN, 1);
        if (maxEn.value() != null) {
            maxPrice = new BigDecimal(maxEn.value());
            work = maxEn.remaining();
        }
        Extract maxAr = extractFirst(work, MAX_PRICE_AR, 1);
        if (maxAr.value() != null && maxPrice == null) {
            maxPrice = new BigDecimal(maxAr.value());
            work = maxAr.remaining();
        }

        Extract minEn = extractFirst(work, MIN_PRICE_EN, 1);
        if (minEn.value() != null) {
            minPrice = new BigDecimal(minEn.value());
            work = minEn.remaining();
        }
        Extract minAr = extractFirst(work, MIN_PRICE_AR, 1);
        if (minAr.value() != null && minPrice == null) {
            minPrice = new BigDecimal(minAr.value());
            work = minAr.remaining();
        }

        Extract cheap = extractFirst(work, CHEAP, 0);
        if (cheap.value() != null) {
            work = cheap.remaining();
            if (maxPrice == null) {
                maxPrice = CHEAP_DEFAULT_MAX_PRICE;
            }
        }

        // 5. Categories from the original phrase (category words stay in the keyword text where meaningful).
        Set<OfferCategory> categories = EnumSet.noneOf(OfferCategory.class);
        String lowerOriginal = original.toLowerCase(Locale.ROOT);
        for (Map.Entry<OfferCategory, List<String>> entry : CATEGORY_SYNONYMS.entrySet()) {
            for (String synonym : entry.getValue()) {
                if (containsSynonym(lowerOriginal, synonym)) {
                    categories.add(entry.getKey());
                    break;
                }
            }
        }

        // 6. Keywords from the cleaned working text.
        String keywords = cleanKeywords(work);

        return new SearchIntent(categories, keywords, latitude, longitude, radiusMetres, minPrice, maxPrice, countryCode);
    }

    private static String cleanKeywords(String work) {
        String spaced = work.replaceAll("[\\p{Punct}،؛؟]+", " ").trim();
        if (spaced.isEmpty()) {
            return null;
        }
        List<String> tokens = new ArrayList<>();
        for (String raw : spaced.split("\\s+")) {
            String token = raw.trim().toLowerCase(Locale.ROOT);
            if (token.isEmpty() || token.length() <= 1) {
                continue;
            }
            if (STOPWORDS.contains(token)) {
                continue;
            }
            if (token.chars().allMatch(Character::isDigit)) {
                continue;
            }
            tokens.add(token);
        }
        if (tokens.isEmpty()) {
            return null;
        }
        return String.join(" ", tokens);
    }

    private static RadiusMatch extractRadius(String work) {
        // English radius with an explicit unit.
        Extract r = extractWithTwoGroups(work, RADIUS_WITH_UNIT, 1, 2);
        if (r.value() != null) {
            return new RadiusMatch(r.remaining(), metres(r.value(), r.value2()));
        }
        // English bare "radius N".
        Extract bare = extractWithTwoGroups(work, RADIUS_BARE, 1, 2);
        if (bare.value() != null) {
            return new RadiusMatch(bare.remaining(), metres(bare.value(), bare.value2()));
        }
        // Arabic "خلال 5 كم".
        Extract arPrefix = extractWithTwoGroups(work, ARABIC_RADIUS_PREFIX, 1, 2);
        if (arPrefix.value() != null) {
            return new RadiusMatch(arPrefix.remaining(), metres(arPrefix.value(), arPrefix.value2()));
        }
        // Arabic bare "5 كم".
        Extract arUnit = extractWithTwoGroups(work, ARABIC_RADIUS_UNIT, 1, 2);
        if (arUnit.value() != null) {
            return new RadiusMatch(arUnit.remaining(), metres(arUnit.value(), arUnit.value2()));
        }
        return null;
    }

    private static int metres(String number, String unit) {
        double value = Double.parseDouble(number);
        String normalized = unit == null ? "km" : unit.toLowerCase(Locale.ROOT);
        boolean isMetres =
            normalized.equals("m") ||
            normalized.equals("meter") ||
            normalized.equals("meters") ||
            normalized.equals("metre") ||
            normalized.equals("metres") ||
            normalized.equals("متر");
        double metres = isMetres ? value : value * 1000d;
        long rounded = Math.round(metres);
        int clamped = (int) Math.max(MIN_RADIUS_METRES, Math.min(MAX_RADIUS_METRES, rounded));
        return clamped;
    }

    private static CityMatch findCity(String work) {
        for (City city : CITIES) {
            for (String name : city.names()) {
                if (nameMatches(work, name)) {
                    return new CityMatch(city, name);
                }
            }
        }
        return null;
    }

    private static boolean nameMatches(String work, String name) {
        if (isAscii(name)) {
            return Pattern.compile("\\b" + Pattern.quote(name) + "\\b", FLAGS)
                .matcher(work)
                .find();
        }
        return work.contains(name);
    }

    private static String removeLiteralName(String work, String name) {
        if (isAscii(name)) {
            return work.replaceAll("(?i)\\b" + Pattern.quote(name) + "\\b", " ");
        }
        return work.replace(name, " ");
    }

    private static boolean containsSynonym(String lowerText, String synonym) {
        if (isAscii(synonym)) {
            return Pattern.compile("\\b" + Pattern.quote(synonym) + "\\b")
                .matcher(lowerText)
                .find();
        }
        return lowerText.contains(synonym);
    }

    private static boolean isAscii(String value) {
        return value.chars().allMatch(ch -> ch < 128);
    }

    private static Extract extractFirst(String input, Pattern pattern, int valueGroup) {
        Matcher matcher = pattern.matcher(input);
        if (!matcher.find()) {
            return new Extract(input, null, null);
        }
        String value = matcher.groupCount() >= valueGroup && valueGroup > 0 ? matcher.group(valueGroup) : matcher.group();
        String remaining = input.substring(0, matcher.start()) + " " + input.substring(matcher.end());
        return new Extract(remaining, value, null);
    }

    private static Extract extractWithTwoGroups(String input, Pattern pattern, int group1, int group2) {
        Matcher matcher = pattern.matcher(input);
        if (!matcher.find()) {
            return new Extract(input, null, null);
        }
        String value1 = matcher.group(group1);
        String value2 = matcher.groupCount() >= group2 ? matcher.group(group2) : null;
        String remaining = input.substring(0, matcher.start()) + " " + input.substring(matcher.end());
        return new Extract(remaining, value1, value2);
    }

    private static Map<OfferCategory, List<String>> categorySynonyms() {
        Map<OfferCategory, List<String>> map = new LinkedHashMap<>();
        map.put(
            OfferCategory.DINING,
            List.of(
                "coffee",
                "cafe",
                "café",
                "restaurant",
                "food",
                "eat",
                "eating",
                "lunch",
                "dinner",
                "breakfast",
                "bakery",
                "pizza",
                "burger",
                "dining",
                "مطعم",
                "قهوة",
                "كافيه",
                "طعام",
                "أكل",
                "فطور",
                "غداء",
                "عشاء",
                "وجبة",
                "مخبز"
            )
        );
        map.put(
            OfferCategory.GROCERY,
            List.of("grocery", "groceries", "supermarket", "hypermarket", "market", "بقالة", "سوق", "سوبرماركت", "تموينات")
        );
        map.put(
            OfferCategory.ENTERTAINMENT,
            List.of(
                "cinema",
                "movie",
                "movies",
                "fun",
                "entertainment",
                "game",
                "games",
                "park",
                "tickets",
                "concert",
                "ترفيه",
                "سينما",
                "فيلم",
                "ألعاب",
                "ملاهي"
            )
        );
        map.put(
            OfferCategory.SHOPPING,
            List.of(
                "clothes",
                "clothing",
                "shop",
                "shopping",
                "fashion",
                "shoes",
                "electronics",
                "mall",
                "تسوق",
                "ملابس",
                "أزياء",
                "أحذية",
                "إلكترونيات"
            )
        );
        map.put(
            OfferCategory.TRAVEL,
            List.of(
                "flight",
                "flights",
                "hotel",
                "hotels",
                "travel",
                "trip",
                "booking",
                "airline",
                "سفر",
                "فندق",
                "فنادق",
                "رحلات",
                "طيران",
                "حجز"
            )
        );
        map.put(
            OfferCategory.AUTOMOTIVE,
            List.of(
                "car",
                "cars",
                "fuel",
                "petrol",
                "gas",
                "oil",
                "tires",
                "mechanic",
                "automotive",
                "سيارة",
                "سيارات",
                "وقود",
                "بنزين",
                "زيوت",
                "إطارات"
            )
        );
        map.put(
            OfferCategory.TELECOM,
            List.of(
                "internet",
                "mobile",
                "phone",
                "sim",
                "data",
                "telecom",
                "wifi",
                "اتصالات",
                "إنترنت",
                "انترنت",
                "جوال",
                "هاتف",
                "بيانات"
            )
        );
        map.put(
            OfferCategory.EDUCATION,
            List.of(
                "school",
                "course",
                "courses",
                "education",
                "class",
                "classes",
                "learning",
                "training",
                "تعليم",
                "مدرسة",
                "دورة",
                "دورات",
                "تدريب"
            )
        );
        map.put(
            OfferCategory.FINANCE,
            List.of("bank", "banking", "insurance", "loan", "finance", "credit", "investment", "بنك", "تأمين", "تمويل", "قرض", "استثمار")
        );
        map.put(
            OfferCategory.HEALTH,
            List.of(
                "pharmacy",
                "clinic",
                "hospital",
                "doctor",
                "medicine",
                "health",
                "dental",
                "صيدلية",
                "عيادة",
                "مستشفى",
                "طبيب",
                "دواء",
                "صحة"
            )
        );
        map.put(
            OfferCategory.BEAUTY,
            List.of("salon", "spa", "beauty", "barber", "haircut", "cosmetics", "صالون", "سبا", "تجميل", "حلاق", "عناية")
        );
        map.put(OfferCategory.HOME, List.of("furniture", "home", "house", "decor", "kitchen", "أثاث", "منزل", "ديكور", "مطبخ"));
        map.put(OfferCategory.FAMILY, List.of("kids", "kid", "family", "children", "child", "toys", "nursery", "أطفال", "عائلة", "حضانة"));
        map.put(
            OfferCategory.SERVICES,
            List.of("repair", "cleaning", "service", "services", "maintenance", "laundry", "صيانة", "تنظيف", "خدمات", "خدمة", "غسيل")
        );
        map.put(OfferCategory.OTHER, List.of("other", "miscellaneous", "متنوعة", "أخرى", "اخرى"));
        return map;
    }

    private static List<City> cities() {
        return List.of(
            new City(new String[] { "riyadh", "الرياض" }, 24.7136, 46.6753),
            new City(new String[] { "jeddah", "جدة" }, 21.4858, 39.1925),
            new City(new String[] { "dammam", "الدمام" }, 26.4207, 50.0888),
            new City(new String[] { "khobar", "al khobar", "الخبر" }, 26.2794, 50.2083),
            new City(new String[] { "mecca", "makkah", "مكة" }, 21.3891, 39.8579),
            new City(new String[] { "medina", "madinah", "المدينة" }, 24.5247, 39.5692),
            new City(new String[] { "taif", "الطائف" }, 21.2703, 40.4158),
            new City(new String[] { "abha", "أبها" }, 18.2164, 42.5053),
            new City(new String[] { "tabuk", "تبوك" }, 28.3835, 36.5662),
            new City(new String[] { "buraidah", "بريدة" }, 26.326, 43.975),
            new City(new String[] { "jubail", "الجبيل" }, 27.0046, 49.646),
            new City(new String[] { "yanbu", "ينبع" }, 24.0895, 38.0618),
            new City(new String[] { "hail", "حائل" }, 27.5114, 41.7208),
            new City(new String[] { "najran", "نجران" }, 17.4917, 44.1322),
            new City(new String[] { "jazan", "جازان" }, 16.8892, 42.5511)
        );
    }

    private record City(String[] names, double latitude, double longitude) {}

    private record CityMatch(City city, String matchedName) {}

    private record RadiusMatch(String remaining, int metres) {}

    private record Extract(String remaining, String value, String value2) {}
}
