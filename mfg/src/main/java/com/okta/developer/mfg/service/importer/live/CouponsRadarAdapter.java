package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.SourceDescriptor;
import com.okta.developer.mfg.service.importer.SourceRow;
import com.okta.developer.mfg.service.importer.WarningCode;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Adapter for the Coupons Radar JSON feed: parses the {@code offers} array, keeps GCC markets only and maps each
 * actionable row to a {@link SourceRow.Valid} or a {@link SourceRow.Rejected} for malformed/expired rows.
 */
public class CouponsRadarAdapter implements SourceAdapter {

    static final String SOURCE_ID = "COUPONS_RADAR";
    static final String DISPLAY_NAME = "Coupons Radar";
    static final String DEFAULT_LICENSE = "CC BY 4.0";
    static final String DEFAULT_ATTRIBUTION_URL = "https://couponsradar.com/";
    static final int DEFAULT_PRIORITY = 40;

    private static final int TITLE_MAX = 255;
    private static final int SUMMARY_MAX = 255;
    private static final int ELIGIBILITY_MAX = 255;
    private static final int MERCHANT_MAX = 255;
    private static final int PROMO_CODE_MAX = 128;

    private final SourceConfig config;
    private final FeedHttpClient http;
    private final ObjectMapper mapper;
    private final Clock clock;

    public CouponsRadarAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper, Clock clock) {
        this.config = config == null ? new SourceConfig() : config;
        this.http = http;
        this.mapper = mapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public CouponsRadarAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper) {
        this(config, http, mapper, Clock.systemUTC());
    }

    @Override
    public SourceDescriptor descriptor() {
        SourceDescriptor base = OfferSourceSupport.descriptor(
            SOURCE_ID,
            DISPLAY_NAME,
            DEFAULT_LICENSE,
            config,
            DEFAULT_PRIORITY
        );
        if (base.attributionUrl() != null) {
            return base;
        }
        URI fallback = OfferSourceSupport.uri(DEFAULT_ATTRIBUTION_URL).orElse(null);
        return new SourceDescriptor(base.sourceId(), base.displayName(), base.license(), fallback, base.priority());
    }

    @Override
    public Flux<SourceRow> fetch() {
        return Flux.defer(() ->
            http
                .getText(SOURCE_ID, config.getUrl(), config.getTimeout(), config.effectiveMaxBytes())
                .flatMapMany(body -> Flux.fromIterable(parse(body, clock)))
        );
    }

    List<SourceRow> parse(String body, Clock clock) {
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (Exception e) {
            throw new IllegalArgumentException("Coupons Radar feed is not valid JSON", e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("Coupons Radar feed root must be a JSON object");
        }
        JsonNode offers = root.get("offers");
        if (offers == null || !offers.isArray()) {
            throw new IllegalArgumentException("Coupons Radar feed is missing the 'offers' array");
        }
        LocalDate today = LocalDate.now(clock);
        List<SourceRow> rows = new ArrayList<>();
        for (int index = 0; index < offers.size(); index++) {
            int rowNumber = index + 1;
            JsonNode offer = offers.get(index);
            if (offer == null || !offer.isObject()) {
                rows.add(new SourceRow.Rejected(rowNumber, null, SourceTier.PUBLIC_FEED, List.of("MALFORMED_ROW")));
                continue;
            }
            String country = OfferSourceSupport.normalizeCountry(text(offer, "country"));
            if (country == null) {
                continue;
            }
            rows.add(mapOffer(rowNumber, offer, country, today));
        }
        return rows;
    }

    private SourceRow mapOffer(int rowNumber, JsonNode offer, String country, LocalDate today) {
        String id = text(offer, "id");
        String pageRaw = text(offer, "page");
        String store = text(offer, "store");
        String storeName = text(offer, "store_name");
        String titleEnRaw = text(offer, "title_en");
        String titleArRaw = text(offer, "title_ar");
        String termsEnRaw = text(offer, "terms_en");
        String termsArRaw = text(offer, "terms_ar");
        String code = text(offer, "code");
        String kind = text(offer, "kind");
        String type = text(offer, "type");
        String who = text(offer, "who");
        String channelField = text(offer, "channel");
        String currencyRaw = text(offer, "currency");
        String endsRaw = text(offer, "ends");
        String evidence = text(offer, "evidence");
        String lastCheckedRaw = text(offer, "last_checked");
        BigDecimal pct = decimal(offer, "pct");
        BigDecimal amount = decimal(offer, "amount");
        BigDecimal cap = decimal(offer, "cap");
        BigDecimal min = decimal(offer, "min");

        String upstreamId = id != null ? id : pageRaw;
        String offerKey = upstreamId == null ? null : OfferSourceSupport.stableOfferKey(SOURCE_ID, upstreamId);

        List<String> reasons = new ArrayList<>();
        if (id == null) {
            reasons.add("MISSING_ID");
        }
        URI sourceUri = null;
        if (pageRaw == null) {
            reasons.add("MISSING_SOURCE_URL");
        } else {
            Optional<URI> parsed = OfferSourceSupport.uri(pageRaw);
            if (parsed.isEmpty()) {
                reasons.add("INVALID_SOURCE_URL");
            } else {
                sourceUri = parsed.get();
            }
        }

        String titleEn = OfferSourceSupport.plain(titleEnRaw);
        String titleAr = OfferSourceSupport.plain(titleArRaw);
        if (titleEn == null && titleAr == null) {
            reasons.add("MISSING_TITLE");
        } else if (titleEn == null) {
            titleEn = titleAr;
        }

        LocalDate validTo = null;
        if (endsRaw != null) {
            try {
                validTo = LocalDate.parse(endsRaw);
            } catch (DateTimeParseException e) {
                reasons.add("INVALID_DATE");
            }
            if (validTo != null && validTo.isBefore(today)) {
                reasons.add("EXPIRED");
            }
        }

        LocalDate lastChecked = today;
        if (lastCheckedRaw != null) {
            try {
                LocalDate parsed = LocalDate.parse(lastCheckedRaw);
                lastChecked = parsed.isAfter(today) ? today : parsed;
            } catch (DateTimeParseException e) {
                lastChecked = today;
            }
        }

        if (!reasons.isEmpty()) {
            return new SourceRow.Rejected(rowNumber, offerKey, SourceTier.PUBLIC_FEED, List.copyOf(reasons));
        }

        String merchantSlug = OfferSourceSupport.slug(store != null ? store : storeName);
        String merchantName = OfferSourceSupport.truncate(storeName != null ? storeName : store, MERCHANT_MAX);
        String finalTitleEn = OfferSourceSupport.truncate(titleEn, TITLE_MAX);
        String finalTitleAr = OfferSourceSupport.truncate(titleAr, TITLE_MAX);
        String summaryEn = OfferSourceSupport.truncate(OfferSourceSupport.plain(termsEnRaw), SUMMARY_MAX);
        String summaryAr = OfferSourceSupport.truncate(OfferSourceSupport.plain(termsArRaw), SUMMARY_MAX);
        String promoCode = OfferSourceSupport.truncate(code, PROMO_CODE_MAX);
        String currency = currencyRaw == null ? null : currencyRaw.trim().toUpperCase(Locale.ROOT);
        OfferCategory category = OfferSourceSupport.classifyCategory(store, storeName, titleEn, titleAr);
        OfferBenefitType benefitType = benefitType(type, titleEn, titleAr, pct, amount);
        BigDecimal benefitValue = pct != null ? pct : amount;
        OfferConfidence confidence = confidence(evidence, kind);
        boolean specific = OfferSourceSupport.isSpecificSourceUrl(sourceUri);
        boolean actionable =
            promoCode != null ||
            benefitType != OfferBenefitType.OTHER ||
            benefitValue != null ||
            summaryEn != null ||
            summaryAr != null;
        DatasetTier datasetTier = specific && actionable ? DatasetTier.CORE : DatasetTier.BACKGROUND;
        List<WarningCode> warnings = new ArrayList<>();
        if (!specific) {
            warnings.add(WarningCode.NON_SPECIFIC_SOURCE_URL);
        }
        if (!actionable) {
            warnings.add(WarningCode.NO_OFFER_CONTENT);
        }
        if (finalTitleAr == null) {
            warnings.add(WarningCode.MISSING_ARABIC);
        }
        String eligibilityTextEn = OfferSourceSupport.truncate(
            eligibilityTextEn(termsEnRaw, who, min, cap, channelField, currency),
            ELIGIBILITY_MAX
        );
        String eligibilityTextAr = OfferSourceSupport.truncate(OfferSourceSupport.plain(termsArRaw), ELIGIBILITY_MAX);

        OfferDraft draft = new OfferDraft(
            offerKey,
            SourceTier.PUBLIC_FEED,
            datasetTier,
            sourceUri,
            lastChecked,
            merchantSlug,
            merchantName,
            merchantName,
            category,
            OfferChannel.ONLINE,
            finalTitleEn,
            finalTitleAr,
            summaryEn,
            summaryAr,
            null,
            null,
            null,
            null,
            null,
            null,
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
            eligibilityTextEn,
            eligibilityTextAr,
            null,
            validTo,
            List.of(),
            null,
            null,
            null,
            confidence,
            null,
            currency,
            country,
            "COUNTRY",
            promoCode,
            benefitType,
            benefitValue
        );
        return new SourceRow.Valid(rowNumber, draft, warnings);
    }

    private static OfferBenefitType benefitType(
        String type,
        String titleEn,
        String titleAr,
        BigDecimal pct,
        BigDecimal amount
    ) {
        String lowerType = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        String title = ((titleEn == null ? "" : titleEn) + " " + (titleAr == null ? "" : titleAr)).toLowerCase(Locale.ROOT);
        if ("cashback".equals(lowerType)) {
            return OfferBenefitType.CASHBACK;
        }
        if ("shipping".equals(lowerType)) {
            return OfferBenefitType.FREE_DELIVERY;
        }
        if ("bogo".equals(lowerType) || title.contains("buy one get one") || title.contains("2 for 1")) {
            return OfferBenefitType.BOGO;
        }
        if ("instant".equals(lowerType)) {
            if (pct != null) {
                return OfferBenefitType.PERCENT;
            }
            if (amount != null) {
                return OfferBenefitType.FIXED_AMOUNT;
            }
        }
        return OfferBenefitType.OTHER;
    }

    private static OfferConfidence confidence(String evidence, String kind) {
        String lowerEvidence = evidence == null ? "" : evidence.trim().toLowerCase(Locale.ROOT);
        String lowerKind = kind == null ? "" : kind.trim().toLowerCase(Locale.ROOT);
        if ("verified".equals(lowerEvidence) || "own".equals(lowerEvidence) || "own".equals(lowerKind)) {
            return OfferConfidence.HIGH;
        }
        if ("official".equals(lowerEvidence) || "tested".equals(lowerEvidence)) {
            return OfferConfidence.MEDIUM;
        }
        return OfferConfidence.LOW;
    }

    private static String eligibilityTextEn(
        String termsEn,
        String who,
        BigDecimal min,
        BigDecimal cap,
        String channel,
        String currency
    ) {
        List<String> parts = new ArrayList<>();
        String terms = OfferSourceSupport.plain(termsEn);
        if (terms != null) {
            parts.add(terms);
        }
        if (who != null && !"all".equalsIgnoreCase(who)) {
            parts.add("new".equalsIgnoreCase(who) ? "New customers only" : "Eligible: " + who);
        }
        String unit = currency == null ? "" : " " + currency;
        if (min != null) {
            parts.add("Minimum spend " + number(min) + unit);
        }
        if (cap != null) {
            parts.add("Maximum discount " + number(cap) + unit);
        }
        if (channel != null && !"all".equalsIgnoreCase(channel)) {
            parts.add("Channel: " + channel);
        }
        if (parts.isEmpty()) {
            return null;
        }
        List<String> cleaned = new ArrayList<>(parts.size());
        for (String part : parts) {
            String value = part.trim();
            if (value.endsWith(".")) {
                value = value.substring(0, value.length() - 1);
            }
            if (!value.isEmpty()) {
                cleaned.add(value);
            }
        }
        return cleaned.isEmpty() ? null : String.join("; ", cleaned) + ".";
    }

    private static String number(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asString();
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isNumber()) {
            return value.decimalValue();
        }
        String text = value.asString();
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
