package com.okta.developer.mfg.service.importer.csv;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.SourceDescriptor;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.importer.SourceUrlPolicy;
import com.okta.developer.mfg.service.importer.WarningCode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import reactor.core.publisher.Flux;

/**
 * Reads one `offers.csv` file into {@link SourceRow}s. Every rejection reason is decided here, and a row collects
 * all its failures rather than stopping at the first, so one run reports the whole row.
 *
 * <p>Enum tokens are matched case-sensitively against the generated enumerations: a lowercase token is an
 * {@code unknown <column> '<value>'} rejection, never a silent fallback. Pipe lists are split and trimmed; a blank
 * cell becomes {@code null} (or an empty list) so an empty Arabic column cannot turn into text.
 *
 * <p>{@code dataset_tier} defaults to {@code BACKGROUND} when empty. The strict rules (specific source URL, stated
 * offer content) reject a {@code CORE} row and only warn on a {@code BACKGROUND} row. Every column of the
 * legacy 44-column curated contract is required in the header, so a dropped or misspelled tier/flyer/scope
 * column can never silently downgrade a whole file into background rows. The source/market and benefit columns
 * are optional: parsed when the header contains them, null when omitted. The adapter's {@link #descriptor()}
 * carries the configured source id (default {@code SEED}); the file-drop and admin callers configure
 * {@code FILE_DROP_CSV} and {@code ADMIN_UPLOAD}.
 */
public final class CsvOfferSourceAdapter implements SourceAdapter {

    private static final Set<String> DAYS_OF_WEEK = Set.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");
    private static final String LIST_SEPARATOR = "\\|";
    private static final Pattern STATED_DISCOUNT = Pattern.compile(
        "(?i)(%|\\boff\\b|discount|\\bbogo\\b|buy\\s*(?:1|one)\\s*get\\s*(?:1|one)|half[\\s-]?price|خصومات|خصم|تخفيضات|تخفيض)"
    );

    /**
     * The optional source/market and benefit columns: parsed when the header carries them, null when it does not,
     * so legacy seed and file-drop files keep working unchanged.
     */
    private static final Set<String> OPTIONAL_COLUMNS = Set.of(
        "currency",
        "country_code",
        "market_scope",
        "promo_code",
        "benefit_type",
        "benefit_value",
        "affiliate_merchant",
        "affiliate_program",
        "affiliate_destination_url",
        "affiliate_coupon_code",
        "affiliate_commission_type",
        "affiliate_commission_rate",
        "affiliate_cookie_window_days",
        "affiliate_disclosure",
        "affiliate_last_verified_at"
    );

    /**
     * The legacy CSV columns this adapter requires, derived from {@link OfferDraft}'s components rather than
     * written out again: the draft is the contract every cell lands in, so a component added there demands the
     * matching {@code snake_case} column instead of silently degrading a whole file into per-row rejections.
     */
    private static final List<String> REQUIRED_COLUMNS = Arrays.stream(OfferDraft.class.getRecordComponents())
        .map(RecordComponent::getName)
        .map(CsvOfferSourceAdapter::snakeCase)
        .filter(column -> !OPTIONAL_COLUMNS.contains(column))
        .toList();

    /** The source id a plain CSV adapter reports unless the caller configures another one (seed/CLI path). */
    public static final String DEFAULT_SOURCE_ID = "SEED";

    private final Path offersCsv;
    private final CityRegistry cities;
    private final SourceDescriptor descriptor;

    public CsvOfferSourceAdapter(Path offersCsv) {
        this(offersCsv, CityRegistry.load(), SourceDescriptor.seed());
    }

    public CsvOfferSourceAdapter(Path offersCsv, String sourceId) {
        this(offersCsv, CityRegistry.load(), SourceDescriptor.forCsv(sourceId));
    }

    public CsvOfferSourceAdapter(Path offersCsv, CityRegistry cities) {
        this(offersCsv, cities, SourceDescriptor.seed());
    }

    public CsvOfferSourceAdapter(Path offersCsv, CityRegistry cities, String sourceId) {
        this(offersCsv, cities, SourceDescriptor.forCsv(sourceId));
    }

    private CsvOfferSourceAdapter(Path offersCsv, CityRegistry cities, SourceDescriptor descriptor) {
        this.offersCsv = offersCsv;
        this.cities = cities;
        this.descriptor = descriptor;
    }

    @Override
    public SourceDescriptor descriptor() {
        return descriptor;
    }

    @Override
    public Flux<SourceRow> fetch() {
        return Flux.defer(() -> Flux.fromIterable(parse()));
    }

    private List<SourceRow> parse() {
        try {
            CsvTable table = CsvTable.read(offersCsv);
            requireColumns(table.headers());
            List<CsvRow> rows = table.rows();
            List<SourceRow> sourceRows = new ArrayList<>(rows.size());
            for (CsvRow row : rows) {
                sourceRows.add(readRow(row));
            }
            return sourceRows;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + offersCsv, e);
        }
    }

    /**
     * Refuses a file whose header row does not describe the offer contract, which is what a user uploading the
     * wrong spreadsheet produces. A file with no header row at all is a legitimate empty import and yields no
     * rows rather than an error.
     */
    private void requireColumns(List<String> headers) {
        if (headers.isEmpty()) {
            return;
        }
        List<String> missing = REQUIRED_COLUMNS.stream()
            .filter(column -> !headers.contains(column))
            .toList();
        if (!missing.isEmpty()) {
            throw new OfferCsvFormatException(offersCsv.getFileName() + " is missing required columns: " + String.join(", ", missing));
        }
    }

    private static String snakeCase(String componentName) {
        StringBuilder column = new StringBuilder(componentName.length() + 4);
        for (char character : componentName.toCharArray()) {
            if (Character.isUpperCase(character)) {
                column.append('_').append(Character.toLowerCase(character));
            } else {
                column.append(character);
            }
        }
        return column.toString();
    }

    private SourceRow readRow(CsvRow row) {
        List<String> reasons = new ArrayList<>();
        List<WarningCode> warnings = new ArrayList<>();

        String offerKey = text(row, "offer_key");
        if (offerKey == null) {
            reasons.add("offer_key is required");
        }
        // Checked here rather than left to the schema: an empty slug violates `merchant NOT NULL slug` inside the
        // stream and aborts the whole run mid-file, and an offer with no English title would be imported ACTIVE
        // and untitled.
        String merchantSlug = text(row, "merchant_slug");
        if (merchantSlug == null) {
            reasons.add("merchant_slug is required");
        }
        String merchantNameEn = text(row, "merchant_name_en");
        if (merchantNameEn == null) {
            reasons.add("merchant_name_en is required");
        }
        String titleEn = text(row, "title_en");
        if (titleEn == null) {
            reasons.add("title_en is required");
        }
        SourceTier sourceTier = enumValue(SourceTier.class, row, "source_tier", true, reasons);
        DatasetTier datasetTier = datasetTier(row, reasons);
        boolean core = datasetTier == DatasetTier.CORE;

        URI sourceUrl = null;
        String sourceUrlText = text(row, "source_url");
        if (sourceUrlText == null) {
            reasons.add("source_url is required");
        } else {
            try {
                sourceUrl = URI.create(sourceUrlText);
            } catch (IllegalArgumentException e) {
                reasons.add("'" + sourceUrlText + "' is not a valid url");
            }
        }
        if (sourceUrl != null && !SourceUrlPolicy.isSpecificOfferPage(sourceUrl)) {
            if (core) {
                reasons.add("NON_SPECIFIC_SOURCE_URL: source_url must be a specific offer page");
            } else {
                warnings.add(WarningCode.NON_SPECIFIC_SOURCE_URL);
            }
        }

        LocalDate lastVerifiedAt = null;
        String lastVerifiedText = text(row, "last_verified_at");
        if (lastVerifiedText == null) {
            reasons.add("last_verified_at is required");
        } else {
            lastVerifiedAt = date(lastVerifiedText, reasons);
        }

        String latitudeText = text(row, "latitude");
        String longitudeText = text(row, "longitude");
        Double latitude = decimal(latitudeText, reasons);
        Double longitude = decimal(longitudeText, reasons);
        String city = text(row, "city");
        if ((latitude != null) != (longitude != null)) {
            reasons.add("latitude and longitude must both be present or both be empty");
        } else if (latitude != null && city == null) {
            reasons.add("MISSING_CITY: city required when latitude/longitude are present");
        }
        if (city != null && !cities.isValidNameEn(city)) {
            reasons.add("UNKNOWN_CITY: city '" + city + "' is not in cities.csv");
        }

        EligibilityKind eligibilityKind = enumValue(EligibilityKind.class, row, "eligibility_kind", false, reasons);
        String programmeKey = text(row, "programme_key");
        if (eligibilityKind == EligibilityKind.PROGRAMME && programmeKey == null) {
            reasons.add("programme_key required when eligibility_kind = PROGRAMME");
        }

        List<String> daysOfWeek = list(row, "days_of_week");
        for (String day : daysOfWeek) {
            if (!DAYS_OF_WEEK.contains(day)) {
                reasons.add("days_of_week token '" + day + "' is not MON..SUN");
            }
        }

        String summaryEn = text(row, "summary_en");
        BigDecimal priceSar = decimalBigDecimal(text(row, "price_sar"), reasons);
        BigDecimal originalPriceSar = decimalBigDecimal(text(row, "original_price_sar"), reasons);
        String flyerUrl = text(row, "flyer_url");
        Integer flyerPages = integer(text(row, "flyer_pages"), reasons);
        if (!hasOfferContent(titleEn, summaryEn, priceSar, originalPriceSar, flyerUrl, flyerPages)) {
            if (core) {
                reasons.add("NO_OFFER_CONTENT: CORE row needs a stated discount, price or flyer");
            } else {
                warnings.add(WarningCode.NO_OFFER_CONTENT);
            }
        }

        String affiliateDestinationUrlText = text(row, "affiliate_destination_url");
        URI affiliateDestinationUrl = affiliateDestinationUrl(affiliateDestinationUrlText, reasons);
        BigDecimal affiliateCommissionRate = decimalBigDecimal(text(row, "affiliate_commission_rate"), reasons);
        Integer affiliateCookieWindowDays = integer(text(row, "affiliate_cookie_window_days"), reasons);
        if (affiliateCookieWindowDays != null && affiliateCookieWindowDays < 0) {
            reasons.add("affiliate_cookie_window_days must be >= 0");
            affiliateCookieWindowDays = null;
        }
        Boolean affiliateDisclosure = affiliateDisclosure(text(row, "affiliate_disclosure"), reasons);

        OfferDraft draft = new OfferDraft(
            offerKey,
            sourceTier,
            datasetTier,
            sourceUrl,
            lastVerifiedAt,
            merchantSlug,
            merchantNameEn,
            text(row, "merchant_name_ar"),
            enumValue(OfferCategory.class, row, "category", true, reasons),
            enumValue(OfferChannel.class, row, "channel", true, reasons),
            titleEn,
            text(row, "title_ar"),
            summaryEn,
            text(row, "summary_ar"),
            enumValue(OfferCondition.class, row, "condition", false, reasons),
            priceSar,
            originalPriceSar,
            flyerUrl,
            flyerPages,
            city,
            text(row, "address_en"),
            text(row, "address_ar"),
            latitude,
            longitude,
            text(row, "phone"),
            text(row, "website"),
            text(row, "app_url"),
            text(row, "deep_link"),
            eligibilityKind,
            list(row, "card_keys"),
            list(row, "card_issuers"),
            list(row, "card_networks"),
            list(row, "card_types"),
            programmeKey,
            text(row, "eligibility_text_en"),
            text(row, "eligibility_text_ar"),
            date(text(row, "valid_from"), reasons),
            date(text(row, "valid_to"), reasons),
            daysOfWeek,
            time(text(row, "start_time"), reasons),
            time(text(row, "end_time"), reasons),
            text(row, "timezone"),
            enumValue(OfferConfidence.class, row, "confidence", false, reasons),
            text(row, "notes"),
            text(row, "currency"),
            text(row, "country_code"),
            text(row, "market_scope"),
            text(row, "promo_code"),
            enumValue(OfferBenefitType.class, row, "benefit_type", false, reasons),
            decimalBigDecimal(text(row, "benefit_value"), reasons),
            text(row, "affiliate_merchant"),
            text(row, "affiliate_program"),
            affiliateDestinationUrl,
            text(row, "affiliate_coupon_code"),
            text(row, "affiliate_commission_type"),
            affiliateCommissionRate,
            affiliateCookieWindowDays,
            affiliateDisclosure,
            date(text(row, "affiliate_last_verified_at"), reasons)
        );

        if (reasons.isEmpty()) {
            return new SourceRow.Valid(row.rowNumber(), draft, warnings);
        }
        return new SourceRow.Rejected(row.rowNumber(), offerKey, sourceTier, reasons);
    }

    private static DatasetTier datasetTier(CsvRow row, List<String> reasons) {
        String value = text(row, "dataset_tier");
        if (value == null) {
            return DatasetTier.BACKGROUND;
        }
        try {
            return DatasetTier.valueOf(value);
        } catch (IllegalArgumentException e) {
            reasons.add("unknown dataset_tier '" + value + "'");
            return null;
        }
    }

    private static boolean hasOfferContent(
        String titleEn,
        String summaryEn,
        BigDecimal priceSar,
        BigDecimal originalPriceSar,
        String flyerUrl,
        Integer flyerPages
    ) {
        return (
            priceSar != null ||
            originalPriceSar != null ||
            flyerUrl != null ||
            flyerPages != null ||
            statesDiscount(titleEn) ||
            statesDiscount(summaryEn)
        );
    }

    private static boolean statesDiscount(String value) {
        return value != null && STATED_DISCOUNT.matcher(value).find();
    }

    private static String text(CsvRow row, String column) {
        String value = row.get(column).trim();
        return value.isEmpty() ? null : value;
    }

    private static List<String> list(CsvRow row, String column) {
        String value = text(row, column);
        if (value == null) {
            return List.of();
        }
        return Arrays.stream(value.split(LIST_SEPARATOR))
            .map(String::trim)
            .filter(token -> !token.isEmpty())
            .toList();
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, CsvRow row, String column, boolean required, List<String> reasons) {
        String value = text(row, column);
        if (value == null) {
            if (required) {
                reasons.add("unknown " + column + " ''");
            }
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            reasons.add("unknown " + column + " '" + value + "'");
            return null;
        }
    }

    private static URI affiliateDestinationUrl(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (
                scheme == null ||
                host == null ||
                host.isBlank() ||
                (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
            ) {
                reasons.add("'" + value + "' is not a valid affiliate destination url");
                return null;
            }
            return uri;
        } catch (IllegalArgumentException e) {
            reasons.add("'" + value + "' is not a valid affiliate destination url");
            return null;
        }
    }

    private static Boolean affiliateDisclosure(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        reasons.add("unknown affiliate_disclosure '" + value + "'");
        return null;
    }

    private static LocalDate date(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            reasons.add("'" + value + "' is not a valid date");
            return null;
        }
    }

    private static LocalTime time(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            reasons.add("'" + value + "' is not a valid time");
            return null;
        }
    }

    private static BigDecimal decimalBigDecimal(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            reasons.add("'" + value + "' is not a valid decimal");
            return null;
        }
    }

    private static Double decimal(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException e) {
            reasons.add("'" + value + "' is not a valid decimal");
            return null;
        }
    }

    private static Integer integer(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            reasons.add("'" + value + "' is not a valid integer");
            return null;
        }
    }
}
