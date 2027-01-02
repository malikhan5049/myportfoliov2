package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.SourceDescriptor;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.importer.WarningCode;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import reactor.core.publisher.Flux;

/**
 * Shared WordPress RSS 2.0 adapter mapping: one publication-level in-store KSA offer per {@code <item>}. Subclasses
 * declare source identity and default category; merchant extraction can be overridden.
 */
public abstract class AbstractRssOfferAdapter implements SourceAdapter {

    public static final String DEFAULT_LICENSE = "Public RSS";

    protected static final int TITLE_MAX = 255;
    protected static final int SUMMARY_MAX = 255;
    protected static final int MERCHANT_MAX = 255;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    private static final List<String> ACTION_KEYWORDS = List.of(
        "عروض",
        "تخفيضات",
        "خصم",
        "عرض",
        "ريال",
        "مجانا",
        "offer",
        "sale",
        "discount",
        "deal",
        "free",
        "price"
    );

    private static final Set<String> STOP_TOKENS = Set.of(
        "الاثنين",
        "الاحد",
        "الثلاثاء",
        "الاربعاء",
        "الخميس",
        "الجمعه",
        "السبت",
        "اليوم",
        "بسعر",
        "في",
        "علي",
        "لمده",
        "بصفحه",
        "يناير",
        "فبراير",
        "مارس",
        "ابريل",
        "مايو",
        "يونيو",
        "يوليو",
        "اغسطس",
        "سبتمبر",
        "اكتوبر",
        "نوفمبر",
        "ديسمبر",
        "january",
        "february",
        "march",
        "april",
        "may",
        "june",
        "july",
        "august",
        "september",
        "october",
        "november",
        "december",
        "jan",
        "feb",
        "mar",
        "apr",
        "jun",
        "jul",
        "aug",
        "sep",
        "sept",
        "oct",
        "nov",
        "dec"
    );

    private static final List<Brand> BRANDS = List.of(
        brand("panda", "Panda", "بنده", "Panda", "بنده"),
        brand("othaim", "Othaim Markets", "العثيم", "Othaim", "العثيم"),
        brand("lulu", "LuLu", "لولو", "LuLu", "Lulu", "لولو"),
        brand("danube", "Danube", "الدانوب", "Danube", "الدانوب"),
        brand("tamimi", "Tamimi Markets", "التميمي", "Tamimi", "التميمي"),
        brand("carrefour", "Carrefour", "كارفور", "Carrefour", "كارفور"),
        brand("nesto", "Nesto", "نستو", "Nesto", "نستو"),
        brand("bindawood", "BinDawood", "بن داود", "BinDawood", "Bindawood", "بن داود"),
        brand("ramez", "Ramez", "رامز", "Ramez", "رامز"),
        brand("mark-save", "Mark & Save", "مارك اند سيف", "Mark & Save", "Mark and Save", "مارك اند سيف"),
        brand("farm-superstores", "Farm Superstores", "المزرعة", "Farm", "المزرعة"),
        brand("extra", "eXtra", "اكسترا", "eXtra", "اكسترا"),
        brand("al-wafa", "Al Wafa", "الوفاء", "Al Wafa", "الوفاء"),
        brand("hasad", "Hasad", "حصاد", "Hasad", "حصاد"),
        brand("kabayan", "Kabayan", "كبيان", "Kabayan", "كبيان"),
        brand("nidar", "Nidar", "نضار", "Nidar", "نضار"),
        brand("al-raya", "Al Raya", "الراية", "Al Raya", "الراية"),
        brand("qasr-al-awani", "Qasr Al Awani", "قصر الاواني", "Qasr Al Awani", "قصر الاواني"),
        brand("may-mart", "My Mart", "ماي مارت", "My Mart", "ماي مارت"),
        brand("makkah-hyper", "Makkah Hyper", "مكه هايبر", "Makkah Hyper", "مكه هايبر"),
        brand("mazaya", "Mazaya", "مزايا", "mazaya", "مزايا"),
        brand("pinas", "Pinas", "بيناس", "pinas", "بيناس"),
        brand("al-dukkan", "Al Dukkan", "الدكان", "al-dukkan", "الدكان")
    );

    protected final String sourceId;
    protected final String displayName;
    private final SourceConfig config;
    private final FeedHttpClient http;
    private final CityExtractor cityExtractor;
    private final Clock clock;
    private final String defaultAttribution;
    private final int defaultPriority;
    private final OfferCategory defaultCategory;
    private final boolean forceCategory;

    protected AbstractRssOfferAdapter(
        SourceConfig config,
        FeedHttpClient http,
        CityRegistry cities,
        Clock clock,
        String sourceId,
        String displayName,
        String defaultAttribution,
        int defaultPriority,
        OfferCategory defaultCategory,
        boolean forceCategory
    ) {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank");
        }
        this.sourceId = sourceId.trim();
        this.displayName = displayName == null || displayName.isBlank() ? this.sourceId : displayName.trim();
        this.config = config == null ? new SourceConfig() : config;
        this.http = http;
        this.cityExtractor = new CityExtractor(cities);
        this.clock = clock == null ? Clock.systemUTC() : clock;
        this.defaultAttribution = defaultAttribution;
        this.defaultPriority = defaultPriority;
        this.defaultCategory = defaultCategory;
        this.forceCategory = forceCategory;
    }

    @Override
    public SourceDescriptor descriptor() {
        SourceDescriptor base = OfferSourceSupport.descriptor(
            sourceId,
            displayName,
            DEFAULT_LICENSE,
            config,
            defaultPriority
        );
        if (base.attributionUrl() != null) {
            return base;
        }
        URI fallback = OfferSourceSupport.uri(defaultAttribution).orElse(null);
        return new SourceDescriptor(base.sourceId(), base.displayName(), base.license(), fallback, base.priority());
    }

    @Override
    public Flux<SourceRow> fetch() {
        return Flux.defer(() ->
            http
                .getText(sourceId, config.getUrl(), config.getTimeout(), config.effectiveMaxBytes())
                .flatMapMany(body -> Flux.fromIterable(mapItems(RssFeedParser.parse(body))))
        );
    }

    public List<SourceRow> mapItems(List<RssItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(clock);
        List<SourceRow> rows = new ArrayList<>(items.size());
        for (RssItem item : items) {
            rows.add(mapItem(item, today));
        }
        return List.copyOf(rows);
    }

    protected Merchant extractMerchant(RssItem item, String plainTitle, List<String> categories) {
        String title = plainTitle == null ? "" : plainTitle;
        String categoryText = categories == null ? "" : String.join(" ", categories);
        String haystack = normalizeText(title) + " " + normalizeText(categoryText);
        for (Brand brand : BRANDS) {
            for (String alias : brand.aliases()) {
                if (matchesAlias(haystack, alias)) {
                    return new Merchant(brand.slug(), brand.nameEn(), brand.nameAr());
                }
            }
        }
        String extracted = extractBrandFallback(title);
        if (extracted != null) {
            String slug = OfferSourceSupport.slug(extracted);
            if (slug == null || slug.isBlank()) {
                slug = fallbackSourceSlug();
            }
            String name = OfferSourceSupport.truncate(extracted, MERCHANT_MAX);
            return new Merchant(slug, name, name);
        }
        String name = OfferSourceSupport.truncate(displayName, MERCHANT_MAX);
        return new Merchant(fallbackSourceSlug(), name, name);
    }

    private SourceRow mapItem(RssItem item, LocalDate today) {
        int rowNumber = item.index() + 1;
        String upstreamId = hasText(item.guid()) ? item.guid() : item.link();
        String offerKey = hasText(upstreamId) ? OfferSourceSupport.stableOfferKey(sourceId, upstreamId) : null;

        List<String> reasons = new ArrayList<>();
        String plainTitle = OfferSourceSupport.plain(item.title());
        if (plainTitle == null) {
            reasons.add("MISSING_TITLE");
        }

        URI sourceUri = null;
        if (!hasText(item.link())) {
            reasons.add("MISSING_SOURCE_URL");
        } else {
            Optional<URI> parsed = OfferSourceSupport.uri(item.link());
            if (parsed.isEmpty()) {
                reasons.add("INVALID_SOURCE_URL");
            } else {
                sourceUri = parsed.get();
            }
        }

        LocalDate lastVerifiedAt = parsePubDate(item.pubDate());
        if (lastVerifiedAt == null) {
            reasons.add("INVALID_PUB_DATE");
        }

        String plainDescription = OfferSourceSupport.plain(item.description());
        LocalDate validTo = OfferDateParser.parseEndDate(plainTitle, plainDescription).orElse(null);
        if (validTo != null && validTo.isBefore(today)) {
            reasons.add("EXPIRED");
        }

        List<String> categories = item.categories() == null ? List.of() : item.categories();
        CityChoice cityChoice = resolveCity(plainTitle, categories, plainDescription);
        if (cityChoice.ambiguous()) {
            reasons.add("AMBIGUOUS_CITY");
        }

        if (!reasons.isEmpty()) {
            return new SourceRow.Rejected(rowNumber, offerKey, SourceTier.PUBLIC_FEED, List.copyOf(reasons));
        }

        String mergedCategories = String.join(" ", categories);
        Merchant merchant = extractMerchant(item, plainTitle, categories);
        if (merchant == null) {
            merchant = fallbackMerchant();
        }
        String merchantSlug = hasText(merchant.slug()) ? merchant.slug().trim() : fallbackSourceSlug();
        String merchantNameEn = OfferSourceSupport.truncate(
            hasText(merchant.nameEn()) ? merchant.nameEn() : displayName,
            MERCHANT_MAX
        );
        String merchantNameAr = OfferSourceSupport.truncate(
            hasText(merchant.nameAr()) ? merchant.nameAr() : displayName,
            MERCHANT_MAX
        );

        OfferCategory category;
        if (forceCategory && defaultCategory != null) {
            category = defaultCategory;
        } else {
            category = OfferSourceSupport.classifyCategory(
                plainTitle,
                mergedCategories,
                merchantNameEn,
                merchantNameAr
            );
            if (category == OfferCategory.SHOPPING && defaultCategory != null) {
                category = defaultCategory;
            }
        }

        boolean specific = OfferSourceSupport.isSpecificSourceUrl(sourceUri);
        boolean actionable = isActionable(plainTitle, plainDescription);
        DatasetTier datasetTier = specific && actionable ? DatasetTier.CORE : DatasetTier.BACKGROUND;

        List<WarningCode> warnings = new ArrayList<>();
        if (!specific) {
            warnings.add(WarningCode.NON_SPECIFIC_SOURCE_URL);
        }
        boolean hasArabic = containsArabic(plainTitle);
        String titleAr = hasArabic ? plainTitle : null;
        if (titleAr == null) {
            warnings.add(WarningCode.MISSING_ARABIC);
        }
        String finalTitleEn = OfferSourceSupport.truncate(plainTitle, TITLE_MAX);
        String finalTitleAr = titleAr == null ? null : OfferSourceSupport.truncate(titleAr, TITLE_MAX);
        String summary = OfferSourceSupport.truncate(plainDescription, SUMMARY_MAX);
        OfferConfidence confidence = datasetTier == DatasetTier.CORE ? OfferConfidence.MEDIUM : OfferConfidence.LOW;

        OfferDraft draft = new OfferDraft(
            offerKey,
            SourceTier.PUBLIC_FEED,
            datasetTier,
            sourceUri,
            lastVerifiedAt,
            merchantSlug,
            merchantNameEn,
            merchantNameAr,
            category,
            OfferChannel.IN_STORE,
            finalTitleEn,
            finalTitleAr,
            summary,
            summary,
            null,
            null,
            null,
            null,
            null,
            cityChoice.city(),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            EligibilityKind.NONE,
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            null,
            null,
            null,
            null,
            validTo,
            List.of(),
            null,
            null,
            null,
            confidence,
            null,
            "SAR",
            "SA",
            "COUNTRY",
            null,
            null,
            null
        );
        return new SourceRow.Valid(rowNumber, draft, List.copyOf(warnings));
    }

    private CityChoice resolveCity(String title, List<String> categories, String description) {
        String categoryText = categories == null ? null : String.join(" ", categories);
        String[] stages = { title, categoryText, description };
        for (String stage : stages) {
            if (stage == null || stage.isBlank()) {
                continue;
            }
            Set<String> found = cityExtractor.findCities(stage);
            if (found.size() > 1) {
                return CityChoice.ambiguousChoice();
            }
            if (found.size() == 1) {
                return new CityChoice(found.iterator().next(), false);
            }
        }
        return new CityChoice(null, false);
    }

    private Merchant fallbackMerchant() {
        String name = OfferSourceSupport.truncate(displayName, MERCHANT_MAX);
        return new Merchant(fallbackSourceSlug(), name, name);
    }

    private String fallbackSourceSlug() {
        String slug = OfferSourceSupport.slug(sourceId);
        return slug == null || slug.isBlank() ? "source" : slug;
    }

    private static LocalDate parsePubDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ZonedDateTime.parse(raw.trim(), DateTimeFormatter.RFC_1123_DATE_TIME)
                .withZoneSameInstant(ZoneOffset.UTC)
                .toLocalDate();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static boolean isActionable(String title, String summary) {
        String haystack = normalizeText(title) + " " + normalizeText(summary);
        for (int i = 0; i < haystack.length(); i++) {
            if (Character.isDigit(haystack.charAt(i))) {
                return true;
            }
        }
        for (String keyword : ACTION_KEYWORDS) {
            if (haystack.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsArabic(String value) {
        if (value == null) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '\u0600' && c <= '\u06FF') {
                return true;
            }
        }
        return false;
    }

    private static String extractBrandFallback(String title) {
        if (title == null || title.isBlank()) {
            return null;
        }
        String normalized = normalizeText(title);
        int marker = normalized.indexOf("عروض");
        if (marker < 0) {
            return null;
        }
        String rest = normalized.substring(marker + "عروض".length()).trim();
        if (rest.isEmpty()) {
            return null;
        }
        List<String> picked = new ArrayList<>();
        for (String token : WHITESPACE.split(rest)) {
            if (token.isBlank()) {
                continue;
            }
            if (picked.size() >= 2 || isStopToken(token)) {
                break;
            }
            picked.add(token);
        }
        return picked.isEmpty() ? null : String.join(" ", picked);
    }

    private static boolean isStopToken(String token) {
        if (STOP_TOKENS.contains(token)) {
            return true;
        }
        for (int i = 0; i < token.length(); i++) {
            if (Character.isDigit(token.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesAlias(String haystack, String alias) {
        if (isAscii(alias)) {
            return containsLatinWord(haystack, alias);
        }
        return haystack.contains(alias);
    }

    private static boolean containsLatinWord(String text, String alias) {
        int from = 0;
        while (true) {
            int index = text.indexOf(alias, from);
            if (index < 0) {
                return false;
            }
            int end = index + alias.length();
            boolean startOk = index == 0 || !isAsciiAlnum(text.charAt(index - 1));
            boolean endOk = end >= text.length() || !isAsciiAlnum(text.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            from = index + 1;
        }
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

    private static String normalizeText(String text) {
        if (text == null) {
            return "";
        }
        String lower = text.toLowerCase(Locale.ROOT).replace('\u00A0', ' ');
        StringBuilder out = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= '\u064B' && c <= '\u065F') || c == '\u0670' || c == '\u0640' || (c >= '\u06D6' && c <= '\u06ED')) {
                continue;
            }
            switch (c) {
                case '\u0622', '\u0623', '\u0625', '\u0671' -> c = '\u0627';
                case '\u0629' -> c = '\u0647';
                case '\u0649' -> c = '\u064A';
                default -> {
                }
            }
            out.append(c);
        }
        return WHITESPACE.matcher(out).replaceAll(" ").trim();
    }

    private static Brand brand(String slug, String nameEn, String nameAr, String... aliases) {
        List<String> normalized = Arrays.stream(aliases)
            .map(AbstractRssOfferAdapter::normalizeText)
            .filter(alias -> !alias.isEmpty())
            .toList();
        return new Brand(slug, nameEn, nameAr, normalized);
    }

    private record Brand(String slug, String nameEn, String nameAr, List<String> aliases) {}

    private record CityChoice(String city, boolean ambiguous) {
        private static CityChoice ambiguousChoice() {
            return new CityChoice(null, true);
        }
    }

    public record Merchant(String slug, String nameEn, String nameAr) {}
}
