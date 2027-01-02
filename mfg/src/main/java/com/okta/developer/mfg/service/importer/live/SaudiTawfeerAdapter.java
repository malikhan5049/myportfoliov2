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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Adapter for the Saudi Tawfeer JSON feed: the payload is a top-level object holding a {@code coupons} array of
 * Saudi offers. Each row maps to a {@link SourceRow.Valid} offer or a {@link SourceRow.Rejected} for
 * malformed/expired/paused rows.
 */
public class SaudiTawfeerAdapter implements SourceAdapter {

    static final String SOURCE_ID = "SAUDI_TAWFEER";
    static final String DISPLAY_NAME = "Saudi Tawfeer";
    static final String DEFAULT_LICENSE = "CC-BY-4.0";
    static final String DEFAULT_ATTRIBUTION_URL = "https://sauditawfeer.com/";
    static final int DEFAULT_PRIORITY = 30;

    private static final int TITLE_MAX = 255;
    private static final int SUMMARY_MAX = 255;
    private static final int ELIGIBILITY_MAX = 255;
    private static final int MERCHANT_MAX = 255;
    private static final int PROMO_CODE_MAX = 128;
    private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%");

    private final SourceConfig config;
    private final FeedHttpClient http;
    private final ObjectMapper mapper;
    private final Clock clock;

    public SaudiTawfeerAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper, Clock clock) {
        this.config = config == null ? new SourceConfig() : config;
        this.http = http;
        this.mapper = mapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public SaudiTawfeerAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper) {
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
            throw new IllegalArgumentException("Saudi Tawfeer feed is not valid JSON", e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("Saudi Tawfeer feed root must be a JSON object");
        }
        JsonNode coupons = root.get("coupons");
        if (coupons == null || !coupons.isArray()) {
            throw new IllegalArgumentException("Saudi Tawfeer feed is missing the 'coupons' array");
        }
        LocalDate today = LocalDate.now(clock);
        List<SourceRow> rows = new ArrayList<>();
        for (int index = 0; index < coupons.size(); index++) {
            int rowNumber = index + 1;
            JsonNode coupon = coupons.get(index);
            if (coupon == null || !coupon.isObject()) {
                rows.add(new SourceRow.Rejected(rowNumber, null, SourceTier.PUBLIC_FEED, List.of("MALFORMED_ROW")));
                continue;
            }
            rows.add(mapCoupon(rowNumber, coupon, today));
        }
        return rows;
    }

    private SourceRow mapCoupon(int rowNumber, JsonNode coupon, LocalDate today) {
        String store = text(coupon, "store");
        String storeNameEn = localized(coupon, "store_name", "en");
        String storeNameAr = localized(coupon, "store_name", "ar");
        String code = text(coupon, "code");
        String offerEn = localized(coupon, "offer", "en");
        String offerAr = localized(coupon, "offer", "ar");
        String fits = text(coupon, "fits");
        BigDecimal percent = decimal(coupon, "percent");
        BigDecimal amount = decimal(coupon, "amount");
        BigDecimal maxDiscount = decimal(coupon, "max_discount");
        BigDecimal minOrder = decimal(coupon, "min_order");
        String currencyRaw = text(coupon, "currency");
        String endsRaw = text(coupon, "ends");
        String pageEn = localized(coupon, "page", "en");
        String pageAr = localized(coupon, "page", "ar");
        String pageRaw = pageEn != null ? pageEn : pageAr;

        JsonNode test = coupon.get("test");
        String testResult = null;
        String lastTestedRaw = null;
        boolean needsRetest = false;
        if (test != null && test.isObject()) {
            testResult = text(test, "result");
            lastTestedRaw = text(test, "last_tested");
            needsRetest = bool(test, "needs_retest");
        }

        String termsEn = joinTerms(coupon, "en");
        String termsAr = joinTerms(coupon, "ar");
        String titleEn = OfferSourceSupport.plain(offerEn);
        String titleAr = OfferSourceSupport.plain(offerAr);

        String offerKey = OfferSourceSupport.stableOfferKey(
            SOURCE_ID,
            nullToEmpty(store) + "|" + nullToEmpty(code) + "|" + nullToEmpty(pageRaw)
        );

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
        if (titleEn == null && titleAr == null) {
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

        String resultLower = testResult == null ? "" : testResult.trim().toLowerCase(Locale.ROOT);
        if ("temporarily_paused".equals(resultLower)) {
            reasons.add("PAUSED");
        }

        LocalDate lastVerifiedAt = today;
        if (lastTestedRaw != null) {
            try {
                LocalDate parsed = LocalDate.parse(lastTestedRaw);
                lastVerifiedAt = parsed.isAfter(today) ? today : parsed;
            } catch (DateTimeParseException e) {
                lastVerifiedAt = today;
            }
        }

        if (!reasons.isEmpty()) {
            return new SourceRow.Rejected(rowNumber, offerKey, SourceTier.PUBLIC_FEED, List.copyOf(reasons));
        }

        String merchantSlug = OfferSourceSupport.slug(store);
        String merchantNameEn = OfferSourceSupport.truncate(storeNameEn, MERCHANT_MAX);
        String merchantNameAr = OfferSourceSupport.truncate(storeNameAr, MERCHANT_MAX);
        String finalTitleEn = OfferSourceSupport.truncate(titleEn, TITLE_MAX);
        String finalTitleAr = OfferSourceSupport.truncate(titleAr, TITLE_MAX);
        String summaryEn = OfferSourceSupport.truncate(OfferSourceSupport.plain(termsEn != null ? termsEn : offerEn), SUMMARY_MAX);
        String summaryAr = OfferSourceSupport.truncate(OfferSourceSupport.plain(termsAr != null ? termsAr : offerAr), SUMMARY_MAX);
        String promoCode = OfferSourceSupport.truncate(code, PROMO_CODE_MAX);
        OfferCategory category = OfferSourceSupport.classifyCategory(store, storeNameEn, offerEn);
        OfferBenefitType benefitType = benefitType(offerEn, percent, amount);
        BigDecimal benefitValue = benefitValue(benefitType, percent, amount, offerEn, offerAr);
        OfferConfidence confidence = confidence(testResult, needsRetest);
        boolean specific = OfferSourceSupport.isSpecificSourceUrl(sourceUri);
        boolean actionable = promoCode != null || benefitType != OfferBenefitType.OTHER || percent != null || amount != null;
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
        String eligibilityEn = OfferSourceSupport.truncate(
            eligibilityText(fits, termsEn, minOrder, maxDiscount, code, false),
            ELIGIBILITY_MAX
        );
        String eligibilityAr = OfferSourceSupport.truncate(
            eligibilityText(fits, termsAr, minOrder, maxDiscount, code, true),
            ELIGIBILITY_MAX
        );
        String currency = currencyRaw == null ? "SAR" : currencyRaw;
        OfferDraft draft = new OfferDraft(
            offerKey, SourceTier.PUBLIC_FEED, datasetTier, sourceUri, lastVerifiedAt,
            merchantSlug, merchantNameEn, merchantNameAr, category, OfferChannel.ONLINE,
            finalTitleEn, finalTitleAr, summaryEn, summaryAr,
            null, null, null, null, null, null, null, null,
            null, null, null, null, null, null,
            EligibilityKind.NONE, List.of(), List.of(), List.of(), List.of(), null,
            eligibilityEn, eligibilityAr, null, validTo, List.of(),
            null, null, null, confidence, null,
            currency, "SA", "COUNTRY", promoCode, benefitType, benefitValue
        );
        return new SourceRow.Valid(rowNumber, draft, warnings);
    }

    private static OfferBenefitType benefitType(String offerEn, BigDecimal percent, BigDecimal amount) {
        String lower = offerEn == null ? "" : offerEn.toLowerCase(Locale.ROOT);
        if (lower.contains("cashback")) {
            return OfferBenefitType.CASHBACK;
        }
        if (lower.contains("free delivery") || lower.contains("shipping")) {
            return OfferBenefitType.FREE_DELIVERY;
        }
        if (percent != null || PERCENT.matcher(lower).find()) {
            return OfferBenefitType.PERCENT;
        }
        if (amount != null) {
            return OfferBenefitType.FIXED_AMOUNT;
        }
        return OfferBenefitType.OTHER;
    }

    private static BigDecimal benefitValue(
        OfferBenefitType type,
        BigDecimal percent,
        BigDecimal amount,
        String offerEn,
        String offerAr
    ) {
        if (type == OfferBenefitType.PERCENT || type == OfferBenefitType.CASHBACK) {
            if (percent != null) {
                return percent;
            }
            BigDecimal extracted = extractPercent(offerEn);
            return extracted != null ? extracted : extractPercent(offerAr);
        }
        return amount;
    }

    private static BigDecimal extractPercent(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = PERCENT.matcher(text);
        return matcher.find() ? new BigDecimal(matcher.group(1)) : null;
    }

    private static OfferConfidence confidence(String result, boolean needsRetest) {
        String lower = result == null ? "" : result.trim().toLowerCase(Locale.ROOT);
        if ("discount_applied".equals(lower) && !needsRetest) {
            return OfferConfidence.HIGH;
        }
        if (needsRetest) {
            return OfferConfidence.MEDIUM;
        }
        if (
            lower.isEmpty() ||
            "not_tested".equals(lower) ||
            "failed".equals(lower) ||
            "rejected".equals(lower) ||
            "temporarily_paused".equals(lower)
        ) {
            return OfferConfidence.LOW;
        }
        return OfferConfidence.MEDIUM;
    }

    private static String eligibilityText(
        String fits,
        String terms,
        BigDecimal minOrder,
        BigDecimal maxDiscount,
        String code,
        boolean arabic
    ) {
        List<String> parts = new ArrayList<>();
        if ("first_order".equalsIgnoreCase(fits)) {
            parts.add(arabic ? "\u0639\u0645\u0644\u0627\u0621 \u062c\u062f\u062f / \u0623\u0648\u0644 \u0637\u0644\u0628" : "New customers / first order");
        } else if ("every_order".equalsIgnoreCase(fits)) {
            parts.add(arabic ? "\u062c\u0645\u064a\u0639 \u0627\u0644\u0639\u0645\u0644\u0627\u0621" : "All customers");
        } else if (fits != null) {
            parts.add(fits);
        }
        if (terms != null) {
            parts.add(terms);
        }
        if (minOrder != null) {
            parts.add((arabic ? "\u0627\u0644\u062d\u062f \u0627\u0644\u0623\u062f\u0646\u0649 \u0644\u0644\u0637\u0644\u0628 " : "") + "SAR " + number(minOrder) + (arabic ? "" : " minimum order"));
        }
        if (maxDiscount != null) {
            parts.add((arabic ? "\u0627\u0644\u062d\u062f \u0627\u0644\u0623\u0642\u0635\u0649 \u0644\u0644\u062e\u0635\u0645 " : "") + "SAR " + number(maxDiscount) + (arabic ? "" : " maximum discount"));
        }
        if (code != null) {
            parts.add((arabic ? "\u0627\u0644\u0643\u0648\u062f " : "Code ") + code);
        }
        if (parts.isEmpty()) {
            return null;
        }
        List<String> cleaned = new ArrayList<>(parts.size());
        for (String part : parts) {
            String value = part.trim();
            while (value.endsWith(".")) {
                value = value.substring(0, value.length() - 1).trim();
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

    private static String localized(JsonNode node, String field, String lang) {
        if (node == null || !node.isObject()) {
            return null;
        }
        JsonNode obj = node.get(field);
        if (obj == null || !obj.isObject()) {
            return null;
        }
        return text(obj, lang);
    }

    private static String joinTerms(JsonNode coupon, String lang) {
        JsonNode terms = coupon.get("terms");
        if (terms == null || !terms.isArray()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (JsonNode term : terms) {
            String value;
            if (term == null || term.isNull()) {
                value = null;
            } else if (term.isObject()) {
                value = text(term, lang);
            } else {
                value = textValue(term);
            }
            if (value != null) {
                parts.add(value);
            }
        }
        return parts.isEmpty() ? null : String.join("; ", parts);
    }

    private static String text(JsonNode node, String field) {
        return node == null || !node.isObject() ? null : textValue(node.get(field));
    }

    private static String textValue(JsonNode value) {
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
        if (node == null || !node.isObject()) {
            return null;
        }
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

    private static boolean bool(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return false;
        }
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return false;
        }
        if (value.isBoolean()) {
            return value.booleanValue();
        }
        return "true".equalsIgnoreCase(textValue(value));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
