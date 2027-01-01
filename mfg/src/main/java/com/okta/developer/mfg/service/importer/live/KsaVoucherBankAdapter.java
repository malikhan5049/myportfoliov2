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
import java.util.Optional;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Adapter for the KSA Voucher bank-offers JSON feed: the payload is a top-level array of Saudi bank card offers.
 * Each row maps to a {@link SourceRow.Valid} card offer or a {@link SourceRow.Rejected} for malformed/expired rows.
 */
public class KsaVoucherBankAdapter implements SourceAdapter {

    static final String SOURCE_ID = "KSA_VOUCHER_BANK";
    static final String DISPLAY_NAME = "KSA Voucher Bank Offers";
    static final String DEFAULT_LICENSE = "CC BY 4.0";
    static final String DEFAULT_ATTRIBUTION_URL = "https://ksa-voucher.com/en/bank-offers/";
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

    public KsaVoucherBankAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper, Clock clock) {
        this.config = config == null ? new SourceConfig() : config;
        this.http = http;
        this.mapper = mapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public KsaVoucherBankAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper) {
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
            throw new IllegalArgumentException("KSA Voucher bank feed is not valid JSON", e);
        }
        if (root == null || !root.isArray()) {
            throw new IllegalArgumentException("KSA Voucher bank feed root must be a JSON array");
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
        String bank = text(offer, "bank");
        String bankName = text(offer, "bank_name");
        String store = text(offer, "store");
        String storeName = text(offer, "store_name");
        String card = text(offer, "card");
        String code = text(offer, "code");
        String walletsExcluded = text(offer, "wallets_excluded");
        boolean oncePerCardholder = bool(offer, "once_per_cardholder");
        String startsRaw = text(offer, "starts");
        String endsRaw = text(offer, "ends");
        String readOnRaw = text(offer, "read_on");
        String sourceRaw = text(offer, "source");
        BigDecimal percent = decimal(offer, "percent");
        BigDecimal amount = decimal(offer, "amount_sar");
        BigDecimal cap = decimal(offer, "cap_sar");
        BigDecimal minOrder = decimal(offer, "min_order_sar");

        String composite = bank + "|" + storeName + "|" + card + "|" + code + "|" + endsRaw + "|" + sourceRaw;
        String offerKey = OfferSourceSupport.stableOfferKey(SOURCE_ID, composite);

        List<String> reasons = new ArrayList<>();
        if (storeName == null) {
            reasons.add("MISSING_MERCHANT");
        }
        URI sourceUri = null;
        if (sourceRaw == null) {
            reasons.add("MISSING_SOURCE_URL");
        } else {
            Optional<URI> parsed = OfferSourceSupport.uri(sourceRaw);
            if (parsed.isEmpty()) {
                reasons.add("INVALID_SOURCE_URL");
            } else {
                sourceUri = parsed.get();
            }
        }

        LocalDate validFrom = null;
        if (startsRaw != null) {
            try {
                validFrom = LocalDate.parse(startsRaw);
            } catch (DateTimeParseException e) {
                reasons.add("INVALID_DATE");
            }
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
        LocalDate readOn = null;
        if (readOnRaw != null) {
            try {
                readOn = LocalDate.parse(readOnRaw);
                if (readOn.isAfter(today)) {
                    readOn = today;
                }
            } catch (DateTimeParseException e) {
                reasons.add("INVALID_DATE");
            }
        }

        if (!reasons.isEmpty()) {
            return new SourceRow.Rejected(rowNumber, offerKey, SourceTier.PUBLIC_FEED, List.copyOf(reasons));
        }

        boolean hasPercent = percent != null;
        boolean hasAmount = amount != null;
        OfferBenefitType benefitType = hasPercent
            ? OfferBenefitType.PERCENT
            : hasAmount
              ? OfferBenefitType.FIXED_AMOUNT
              : OfferBenefitType.OTHER;
        BigDecimal benefitValue = hasPercent ? percent : hasAmount ? amount : null;
        boolean hasBenefit = benefitType != OfferBenefitType.OTHER;

        String titleEn = OfferSourceSupport.truncate(buildTitle(storeName, percent, amount, code), TITLE_MAX);
        String summaryEn = OfferSourceSupport.truncate(
            summary(bankName, card, minOrder, cap, walletsExcluded, oncePerCardholder, code),
            SUMMARY_MAX
        );
        String eligibilityTextEn = OfferSourceSupport.truncate(
            eligibilityText(bankName, card, minOrder, cap, walletsExcluded, oncePerCardholder, code),
            ELIGIBILITY_MAX
        );
        String promoCode = OfferSourceSupport.truncate(code, PROMO_CODE_MAX);
        // The bank name is the card issuer, not the merchant category: including it would file every bank offer
        // under FINANCE because the keyword list matches "bank".
        OfferCategory category = OfferSourceSupport.classifyCategory(store, storeName, card);
        List<String> cardIssuers = bankName == null ? List.of() : List.of(bankName);
        String merchantSlug = OfferSourceSupport.slug(storeName);
        String merchantNameEn = OfferSourceSupport.truncate(storeName, MERCHANT_MAX);
        boolean specific = OfferSourceSupport.isSpecificSourceUrl(sourceUri);
        DatasetTier datasetTier = specific && hasBenefit ? DatasetTier.CORE : DatasetTier.BACKGROUND;
        List<WarningCode> warnings = new ArrayList<>();
        if (!specific) {
            warnings.add(WarningCode.NON_SPECIFIC_SOURCE_URL);
        }
        if (!hasBenefit) {
            warnings.add(WarningCode.NO_OFFER_CONTENT);
        }
        warnings.add(WarningCode.CARD_WITHOUT_CARD_KEYS);
        warnings.add(WarningCode.MISSING_ARABIC);
        OfferConfidence confidence = sourceUri != null && readOn != null ? OfferConfidence.HIGH : OfferConfidence.MEDIUM;
        LocalDate lastVerifiedAt = readOn != null ? readOn : today;

        OfferDraft draft = new OfferDraft(
            offerKey,
            SourceTier.PUBLIC_FEED,
            datasetTier,
            sourceUri,
            lastVerifiedAt,
            merchantSlug,
            merchantNameEn,
            null,
            category,
            OfferChannel.ONLINE,
            titleEn,
            null,
            summaryEn,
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
            null,
            EligibilityKind.CARD,
            List.of(),
            cardIssuers,
            List.of(),
            List.of(),
            null,
            eligibilityTextEn,
            eligibilityTextEn,
            validFrom,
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

    private static String buildTitle(String storeName, BigDecimal percent, BigDecimal amount, String code) {
        if (percent != null) {
            return storeName + ": " + number(percent) + "% off";
        }
        if (amount != null) {
            return storeName + ": SAR " + number(amount) + " off";
        }
        if (code != null) {
            return storeName + ": " + code;
        }
        return storeName;
    }

    private static String summary(
        String bankName,
        String card,
        BigDecimal minOrder,
        BigDecimal cap,
        String walletsExcluded,
        boolean oncePerCardholder,
        String code
    ) {
        List<String> parts = new ArrayList<>();
        String cardRequirement = cardRequirement(bankName, card);
        if (cardRequirement != null) {
            parts.add(cardRequirement);
        }
        addConditions(parts, minOrder, cap, walletsExcluded, oncePerCardholder, code);
        return joinParts(parts);
    }

    private static String eligibilityText(
        String bankName,
        String card,
        BigDecimal minOrder,
        BigDecimal cap,
        String walletsExcluded,
        boolean oncePerCardholder,
        String code
    ) {
        List<String> parts = new ArrayList<>();
        String cardRequirement = cardRequirement(bankName, card);
        if (cardRequirement != null) {
            parts.add("Requires " + cardRequirement);
        }
        addConditions(parts, minOrder, cap, walletsExcluded, oncePerCardholder, code);
        return joinParts(parts);
    }

    private static String cardRequirement(String bankName, String card) {
        if (bankName == null && card == null) {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        if (bankName != null) {
            builder.append(bankName).append(" card");
        } else {
            builder.append("eligible card");
        }
        if (card != null) {
            builder.append(" (").append(card).append(')');
        }
        return builder.toString();
    }

    private static void addConditions(
        List<String> parts,
        BigDecimal minOrder,
        BigDecimal cap,
        String walletsExcluded,
        boolean oncePerCardholder,
        String code
    ) {
        if (minOrder != null) {
            parts.add("SAR " + number(minOrder) + " minimum order");
        }
        if (cap != null) {
            parts.add("SAR " + number(cap) + " maximum discount");
        }
        if (walletsExcluded != null) {
            parts.add("Wallets excluded: " + walletsExcluded);
        }
        if (oncePerCardholder) {
            parts.add("Once per cardholder");
        }
        if (code != null) {
            parts.add("Code " + code);
        }
    }

    private static String joinParts(List<String> parts) {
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

    private static boolean bool(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return false;
        }
        if (value.isBoolean()) {
            return "true".equals(value.toString());
        }
        return "true".equalsIgnoreCase(value.asString());
    }
}
