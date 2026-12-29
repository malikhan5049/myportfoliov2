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
 * Adapter for the KSA Voucher voucher-codes JSON feed: the payload is a top-level array of Saudi voucher codes.
 * Each row maps to a {@link SourceRow.Valid} offer or a {@link SourceRow.Rejected} for malformed/expired rows.
 */
public class KsaVoucherCodesAdapter implements SourceAdapter {

    static final String SOURCE_ID = "KSA_VOUCHER_CODES";
    static final String DISPLAY_NAME = "KSA Voucher Codes";
    static final String DEFAULT_LICENSE = "CC BY 4.0";
    static final String DEFAULT_ATTRIBUTION_URL = "https://ksa-voucher.com/en/";
    static final int DEFAULT_PRIORITY = 20;

    private static final int TITLE_MAX = 255;
    private static final int SUMMARY_MAX = 255;
    private static final int ELIGIBILITY_MAX = 255;
    private static final int MERCHANT_MAX = 255;
    private static final int PROMO_CODE_MAX = 128;

    private final SourceConfig config;
    private final FeedHttpClient http;
    private final ObjectMapper mapper;
    private final Clock clock;

    public KsaVoucherCodesAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper, Clock clock) {
        this.config = config == null ? new SourceConfig() : config;
        this.http = http;
        this.mapper = mapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public KsaVoucherCodesAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper) {
        this(config, http, mapper, Clock.systemUTC());
    }

    @Override
    public SourceDescriptor descriptor() {
        SourceDescriptor base = OfferSourceSupport.descriptor(SOURCE_ID, DISPLAY_NAME, DEFAULT_LICENSE, config, DEFAULT_PRIORITY);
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
            throw new IllegalArgumentException("KSA Voucher codes feed is not valid JSON", e);
        }
        if (root == null || !root.isArray()) {
            throw new IllegalArgumentException("KSA Voucher codes feed root must be a JSON array");
        }
        LocalDate today = LocalDate.now(clock);
        List<SourceRow> rows = new ArrayList<>();
        for (int index = 0; index < root.size(); index++) {
            int rowNumber = index + 1;
            JsonNode offer = root.get(index);
            if (offer == null || !offer.isObject()) {
                rows.add(new SourceRow.Rejected(rowNumber, null, SourceTier.PUBLIC_FEED, List.of("MALFORMED_ROW")));
                continue;
            }
            rows.add(mapOffer(rowNumber, offer, today));
        }
        return rows;
    }

    private SourceRow mapOffer(int rowNumber, JsonNode offer, LocalDate today) {
        String id = text(offer, "id");
        String store = text(offer, "store");
        String code = text(offer, "code");
        String titleEnRaw = text(offer, "title_en");
        String titleArRaw = text(offer, "title_ar");
        String termsEnRaw = text(offer, "terms_en");
        String type = text(offer, "type");
        String audience = text(offer, "audience");
        String channelField = text(offer, "channel");
        BigDecimal percent = decimal(offer, "percent");
        BigDecimal amount = decimal(offer, "amount_sar");
        BigDecimal cap = decimal(offer, "cap_sar");
        BigDecimal minOrder = decimal(offer, "min_order_sar");
        String endsRaw = text(offer, "ends");
        String evidence = text(offer, "evidence");
        String evidenceDateRaw = text(offer, "evidence_date");
        String pageRaw = text(offer, "page");

        String upstreamId = id != null ? id : pageRaw;
        String offerKey = upstreamId == null ? null : OfferSourceSupport.stableOfferKey(SOURCE_ID, upstreamId);

        List<String> reasons = new ArrayList<>();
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
        if (titleEn == null) {
            reasons.add("MISSING_TITLE");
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

        LocalDate lastVerifiedAt = today;
        if (evidenceDateRaw != null) {
            try {
                LocalDate parsed = LocalDate.parse(evidenceDateRaw);
                lastVerifiedAt = parsed.isAfter(today) ? today : parsed;
            } catch (DateTimeParseException e) {
                lastVerifiedAt = today;
            }
        }

        if (!reasons.isEmpty()) {
            return new SourceRow.Rejected(rowNumber, offerKey, SourceTier.PUBLIC_FEED, List.copyOf(reasons));
        }

        String merchantSlug = OfferSourceSupport.slug(store);
        String merchantNameEn = OfferSourceSupport.truncate(store, MERCHANT_MAX);
        String merchantNameAr = merchantNameEn;
        String finalTitleEn = OfferSourceSupport.truncate(titleEn, TITLE_MAX);
        String finalTitleAr = OfferSourceSupport.truncate(titleAr, TITLE_MAX);
        String termsEn = OfferSourceSupport.plain(termsEnRaw);
        String summaryEn = OfferSourceSupport.truncate(termsEn, SUMMARY_MAX);
        String summaryAr = OfferSourceSupport.truncate(termsEn, SUMMARY_MAX);
        String promoCode = OfferSourceSupport.truncate(code, PROMO_CODE_MAX);
        // terms_en is omitted on purpose: generic words such as "delivery" (store credit "after delivery") match
        // SERVICES before the store/title can classify the row, so the merchant and title drive the category.
        OfferCategory category = OfferSourceSupport.classifyCategory(store, titleEnRaw, titleArRaw);
        OfferBenefitType benefitType = benefitType(type, percent, amount);
        BigDecimal benefitValue = benefitValue(benefitType, percent, amount);
        OfferConfidence confidence = confidence(evidence);
        boolean specific = OfferSourceSupport.isSpecificSourceUrl(sourceUri);
        boolean actionable =
            promoCode != null ||
            benefitType != OfferBenefitType.OTHER ||
            percent != null ||
            amount != null ||
            type != null ||
            actionableTitle(titleEn);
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
        String eligibilityText = OfferSourceSupport.truncate(
            eligibilityText(termsEn, audience, channelField, minOrder, cap),
            ELIGIBILITY_MAX
        );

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
            eligibilityText,
            eligibilityText,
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
            promoCode,
            benefitType,
            benefitValue
        );
        return new SourceRow.Valid(rowNumber, draft, warnings);
    }

    private static OfferBenefitType benefitType(String type, BigDecimal percent, BigDecimal amount) {
        String lowerType = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        if ("cashback".equals(lowerType)) {
            return OfferBenefitType.CASHBACK;
        }
        if ("shipping".equals(lowerType)) {
            return OfferBenefitType.FREE_DELIVERY;
        }
        if ("instant".equals(lowerType)) {
            if (percent != null) {
                return OfferBenefitType.PERCENT;
            }
            if (amount != null) {
                return OfferBenefitType.FIXED_AMOUNT;
            }
        }
        return OfferBenefitType.OTHER;
    }

    private static BigDecimal benefitValue(OfferBenefitType benefitType, BigDecimal percent, BigDecimal amount) {
        if ((benefitType == OfferBenefitType.PERCENT || benefitType == OfferBenefitType.CASHBACK) && percent != null) {
            return percent;
        }
        return amount;
    }

    private static OfferConfidence confidence(String evidence) {
        String lower = evidence == null ? "" : evidence.trim().toLowerCase(Locale.ROOT);
        if ("own".equals(lower)) {
            return OfferConfidence.HIGH;
        }
        if ("shop".equals(lower)) {
            return OfferConfidence.MEDIUM;
        }
        return OfferConfidence.LOW;
    }

    private static boolean actionableTitle(String titleEn) {
        if (titleEn == null) {
            return false;
        }
        String lower = titleEn.toLowerCase(Locale.ROOT);
        return lower.contains("discount") || lower.contains("cashback") || lower.contains("free delivery");
    }

    private static String eligibilityText(
        String termsEn,
        String audience,
        String channel,
        BigDecimal minOrder,
        BigDecimal cap
    ) {
        List<String> parts = new ArrayList<>();
        if (termsEn != null) {
            parts.add(termsEn);
        }
        if (audience != null && !"all".equalsIgnoreCase(audience)) {
            parts.add("new".equalsIgnoreCase(audience) ? "New customers only" : "Eligible: " + audience);
        }
        if (channel != null && !"all".equalsIgnoreCase(channel)) {
            parts.add("app".equalsIgnoreCase(channel) ? "App only" : "Channel: " + channel);
        }
        if (minOrder != null) {
            parts.add("SAR " + number(minOrder) + " minimum order");
        }
        if (cap != null) {
            parts.add("SAR " + number(cap) + " maximum discount");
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
        if (value.isNumber()) {
            return value.decimalValue().toPlainString();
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
