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
import java.util.Map;
import java.util.Optional;
import reactor.core.publisher.Flux;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Adapter for the CouponKhassm accredited-codes JSON feed: the payload is an object with a {@code codes} array,
 * and each code declares the GCC markets it applies to plus per-market terms. Every GCC market becomes its own
 * {@link SourceRow.Valid} offer (or a {@link SourceRow.Rejected} when that market has no terms), while code-level
 * defects reject the code once and non-GCC markets are skipped silently.
 */
public class CouponKhassmAdapter implements SourceAdapter {

    static final String SOURCE_ID = "COUPONKHASSM";
    static final String DISPLAY_NAME = "CouponKhassm";
    static final String DEFAULT_LICENSE = "CC BY 4.0";
    static final String DEFAULT_ATTRIBUTION_URL = "https://couponkhassm.com/en/developers/";
    static final int DEFAULT_PRIORITY = 35;
    static final URI SOURCE_URL = URI.create("https://couponkhassm.com/datasets/v1/codes.json");

    private static final String MERCHANT_SLUG = "noon";
    private static final String MERCHANT_NAME_EN = "noon";
    private static final String MERCHANT_NAME_AR = "نون";
    private static final String ACTIVE_STATUS = "accredited_active";

    private static final int TITLE_MAX = 255;
    private static final int SUMMARY_MAX = 255;
    private static final int ELIGIBILITY_MAX = 255;
    private static final int PROMO_CODE_MAX = 128;

    private static final Map<String, String> COUNTRY_CURRENCY = Map.of(
        "SA",
        "SAR",
        "AE",
        "AED",
        "KW",
        "KWD",
        "QA",
        "QAR",
        "BH",
        "BHD",
        "OM",
        "OMR"
    );

    private final SourceConfig config;
    private final FeedHttpClient http;
    private final ObjectMapper mapper;
    private final Clock clock;

    public CouponKhassmAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper, Clock clock) {
        this.config = config == null ? new SourceConfig() : config;
        this.http = http;
        this.mapper = mapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public CouponKhassmAdapter(SourceConfig config, FeedHttpClient http, ObjectMapper mapper) {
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
            throw new IllegalArgumentException("CouponKhassm feed is not valid JSON", e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("CouponKhassm feed root must be a JSON object");
        }
        JsonNode codes = root.get("codes");
        if (codes == null || !codes.isArray()) {
            throw new IllegalArgumentException("CouponKhassm feed is missing the 'codes' array");
        }
        LocalDate today = LocalDate.now(clock);
        List<SourceRow> rows = new ArrayList<>();
        int rowNumber = 1;
        for (int index = 0; index < codes.size(); index++) {
            JsonNode codeNode = codes.get(index);
            if (codeNode == null || !codeNode.isObject()) {
                rows.add(new SourceRow.Rejected(rowNumber++, null, SourceTier.PUBLIC_FEED, List.of("MALFORMED_ROW")));
                continue;
            }
            rowNumber = mapCode(rowNumber, codeNode, today, rows);
        }
        return rows;
    }

    private int mapCode(int rowNumber, JsonNode node, LocalDate today, List<SourceRow> rows) {
        String code = text(node, "code");
        String status = text(node, "status");
        String role = text(node, "role");
        String departmentEn = text(node, "department_en");
        String departmentAr = text(node, "department_ar");
        String listedRaw = text(node, "listed_on");

        List<String> reasons = new ArrayList<>();
        if (code == null) {
            reasons.add("MISSING_CODE");
        }
        if (!ACTIVE_STATUS.equalsIgnoreCase(status)) {
            reasons.add("INACTIVE");
        }
        JsonNode marketsNode = node.get("markets");
        boolean hasMarkets = marketsNode != null && marketsNode.isArray() && marketsNode.size() > 0;
        if (!hasMarkets) {
            reasons.add("MISSING_MARKET");
        }
        List<String> markets = new ArrayList<>();
        if (hasMarkets) {
            for (JsonNode marketNode : marketsNode) {
                String raw = scalarText(marketNode);
                if (raw == null) {
                    continue;
                }
                Optional<String> gcc = OfferSourceSupport.gccCountry(raw);
                if (gcc.isPresent()) {
                    markets.add(gcc.get());
                }
            }
        }

        LocalDate lastVerifiedAt = today;
        if (listedRaw != null) {
            try {
                LocalDate parsed = LocalDate.parse(listedRaw);
                lastVerifiedAt = parsed.isAfter(today) ? today : parsed;
            } catch (DateTimeParseException e) {
                reasons.add("INVALID_DATE");
            }
        }

        if (!reasons.isEmpty()) {
            rows.add(new SourceRow.Rejected(rowNumber++, null, SourceTier.PUBLIC_FEED, List.copyOf(reasons)));
            return rowNumber;
        }

        for (String market : markets) {
            String offerKey = OfferSourceSupport.stableOfferKey(SOURCE_ID, code + "|" + market.toLowerCase(Locale.ROOT));
            JsonNode terms = termsFor(node, market);
            if (terms == null) {
                rows.add(new SourceRow.Rejected(rowNumber++, offerKey, SourceTier.PUBLIC_FEED, List.of("MISSING_TERMS")));
                continue;
            }
            rows.add(mapMarket(
                rowNumber++,
                offerKey,
                code,
                status,
                role,
                departmentEn,
                departmentAr,
                market,
                terms,
                lastVerifiedAt
            ));
        }
        return rowNumber;
    }

    private SourceRow mapMarket(
        int rowNumber,
        String offerKey,
        String code,
        String status,
        String role,
        String departmentEn,
        String departmentAr,
        String market,
        JsonNode terms,
        LocalDate lastVerifiedAt
    ) {
        BigDecimal first = decimal(terms, "first_order_pct");
        BigDecimal existing = decimal(terms, "existing_pct");
        BigDecimal cap = decimal(terms, "cap");
        BigDecimal capExisting = decimal(terms, "cap_existing");
        BigDecimal minOrder = decimal(terms, "min_order");
        String mechanism = text(terms, "mechanism");
        String rawCurrency = text(terms, "currency");
        String currency = currency(rawCurrency, market);

        OfferCategory category = OfferSourceSupport.classifyCategory(departmentEn, departmentAr, code);
        boolean cashbackSignal = cashbackSignal(mechanism, role, departmentEn, departmentAr);
        BigDecimal benefitValue = first != null ? first : existing;
        OfferBenefitType benefitType;
        if (benefitValue == null) {
            benefitType = OfferBenefitType.OTHER;
            benefitValue = null;
        } else if (cashbackSignal) {
            benefitType = OfferBenefitType.CASHBACK;
        } else {
            benefitType = OfferBenefitType.PERCENT;
        }

        String finalTitleEn = OfferSourceSupport.truncate(
            titleEn(first, existing, cap, currency),
            TITLE_MAX
        );
        String finalTitleAr = OfferSourceSupport.truncate(
            titleAr(first, existing, cap, departmentAr, currency),
            TITLE_MAX
        );
        String summaryEn = OfferSourceSupport.truncate(
            summaryEn(first, existing, cap, minOrder, mechanism, currency),
            SUMMARY_MAX
        );
        String summaryAr = OfferSourceSupport.truncate(
            summaryAr(first, existing, cap, minOrder, departmentAr, currency),
            SUMMARY_MAX
        );
        String eligibilityTextEn = OfferSourceSupport.truncate(
            eligibilityTextEn(first, existing, cap, capExisting, minOrder, mechanism, currency),
            ELIGIBILITY_MAX
        );
        String eligibilityTextAr = OfferSourceSupport.truncate(
            eligibilityTextAr(first, existing, cap, capExisting, minOrder, mechanism, currency),
            ELIGIBILITY_MAX
        );
        String promoCode = OfferSourceSupport.truncate(code, PROMO_CODE_MAX);

        boolean specific = OfferSourceSupport.isSpecificSourceUrl(SOURCE_URL);
        boolean actionable =
            code != null && ACTIVE_STATUS.equalsIgnoreCase(status) && terms != null && specific;
        DatasetTier datasetTier = specific && actionable ? DatasetTier.CORE : DatasetTier.BACKGROUND;
        OfferConfidence confidence =
            ACTIVE_STATUS.equalsIgnoreCase(status) && code != null && terms != null
                ? OfferConfidence.HIGH
                : OfferConfidence.LOW;
        List<WarningCode> warnings = new ArrayList<>();
        if (finalTitleAr == null) {
            warnings.add(WarningCode.MISSING_ARABIC);
        }

        OfferDraft draft = new OfferDraft(
            offerKey,
            SourceTier.PUBLIC_FEED,
            datasetTier,
            SOURCE_URL,
            lastVerifiedAt,
            MERCHANT_SLUG,
            MERCHANT_NAME_EN,
            MERCHANT_NAME_AR,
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
            null,
            List.of(),
            null,
            null,
            null,
            confidence,
            null,
            currency,
            market,
            "COUNTRY",
            promoCode,
            benefitType,
            benefitValue
        );
        return new SourceRow.Valid(rowNumber, draft, warnings);
    }

    private static JsonNode termsFor(JsonNode node, String market) {
        JsonNode terms = node.get("terms");
        if (terms == null || !terms.isObject()) {
            return null;
        }
        JsonNode marketTerms = terms.get(market.toLowerCase(Locale.ROOT));
        if (marketTerms == null || !marketTerms.isObject() || marketTerms.size() == 0) {
            return null;
        }
        return marketTerms;
    }

    private static String currency(String raw, String market) {
        if (raw != null && raw.trim().matches("[A-Za-z]{3}")) {
            return raw.trim().toUpperCase(Locale.ROOT);
        }
        return COUNTRY_CURRENCY.getOrDefault(market, "SAR");
    }

    private static boolean cashbackSignal(String mechanism, String role, String departmentEn, String departmentAr) {
        return containsAny(mechanism, "wallet_credit", "wallet credit", "cashback", "cash back") ||
            containsAny(role, "cashback", "cash back") ||
            containsAny(departmentEn, "cashback", "cash back", "wallet") ||
            containsAny(departmentAr, "استرداد", "كاش باك", "محفظة");
    }

    private static boolean containsAny(String value, String... needles) {
        if (value == null) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        for (String needle : needles) {
            if (lower.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String titleEn(BigDecimal first, BigDecimal existing, BigDecimal cap, String currency) {
        StringBuilder title = new StringBuilder("noon: ");
        if (first != null) {
            title.append(number(first)).append("% on first order");
            if (existing != null) {
                title.append(", ").append(number(existing)).append("% after");
            }
        } else if (existing != null) {
            title.append(number(existing)).append("% discount");
        } else {
            title.append("offer");
        }
        if (cap != null) {
            title.append(" (max ").append(currency).append(" ").append(number(cap)).append(")");
        }
        return title.toString();
    }

    private static String titleAr(
        BigDecimal first,
        BigDecimal existing,
        BigDecimal cap,
        String departmentAr,
        String currency
    ) {
        StringBuilder title = new StringBuilder("نون: خصم ");
        if (first != null) {
            title.append(number(first)).append("% على الطلب الأول");
            if (existing != null) {
                title.append(" و").append(number(existing)).append("% بعد ذلك");
            }
        } else if (existing != null) {
            title.append(number(existing)).append("%");
        } else {
            title.append("عرض خاص");
        }
        if (cap != null) {
            title.append(" (بحد أقصى ").append(currency).append(" ").append(number(cap)).append(")");
        }
        if (departmentAr != null && !departmentAr.isBlank()) {
            title.append(" - ").append(departmentAr);
        }
        return title.toString();
    }

    private static String summaryEn(
        BigDecimal first,
        BigDecimal existing,
        BigDecimal cap,
        BigDecimal minOrder,
        String mechanism,
        String currency
    ) {
        List<String> details = new ArrayList<>();
        if (first != null) {
            details.add(number(first) + "% on first order");
        }
        if (existing != null) {
            details.add(number(existing) + "% after that");
        }
        if (cap != null) {
            details.add("max " + currency + " " + number(cap));
        }
        if (minOrder != null) {
            details.add("min order " + currency + " " + number(minOrder));
        }
        String prefix = mechanism == null ? "" : humanize(mechanism) + ": ";
        String body = String.join(", ", details);
        if (prefix.isEmpty() && body.isEmpty()) {
            return null;
        }
        return prefix + body;
    }

    private static String summaryAr(
        BigDecimal first,
        BigDecimal existing,
        BigDecimal cap,
        BigDecimal minOrder,
        String departmentAr,
        String currency
    ) {
        StringBuilder summary = new StringBuilder();
        if (departmentAr != null && !departmentAr.isBlank()) {
            summary.append(departmentAr).append(": ");
        }
        summary.append("خصم ");
        if (first != null) {
            summary.append(number(first)).append("% على الطلب الأول");
        }
        if (existing != null) {
            if (first != null) {
                summary.append(" و");
            }
            summary.append(number(existing)).append("% بعد ذلك");
        }
        if (first == null && existing == null) {
            summary.append("على الطلبات");
        }
        if (cap != null) {
            summary.append("، بحد أقصى ").append(currency).append(" ").append(number(cap));
        }
        if (minOrder != null) {
            summary.append("، الحد الأدنى للطلب ").append(currency).append(" ").append(number(minOrder));
        }
        return summary.toString();
    }

    private static String eligibilityTextEn(
        BigDecimal first,
        BigDecimal existing,
        BigDecimal cap,
        BigDecimal capExisting,
        BigDecimal minOrder,
        String mechanism,
        String currency
    ) {
        List<String> parts = new ArrayList<>();
        if (first != null) {
            parts.add(number(first) + "% on first order");
        }
        if (existing != null) {
            parts.add(number(existing) + "% for existing customers");
        }
        if (cap != null) {
            parts.add("Maximum discount " + currency + " " + number(cap));
        }
        if (capExisting != null) {
            parts.add("Maximum discount for existing customers " + currency + " " + number(capExisting));
        }
        if (minOrder != null) {
            parts.add("Minimum order " + currency + " " + number(minOrder));
        }
        if (mechanism != null) {
            parts.add("Mechanism: " + mechanism);
        }
        return parts.isEmpty() ? null : String.join("; ", parts) + ".";
    }

    private static String eligibilityTextAr(
        BigDecimal first,
        BigDecimal existing,
        BigDecimal cap,
        BigDecimal capExisting,
        BigDecimal minOrder,
        String mechanism,
        String currency
    ) {
        List<String> parts = new ArrayList<>();
        if (first != null) {
            parts.add(number(first) + "% على الطلب الأول");
        }
        if (existing != null) {
            parts.add(number(existing) + "% للعملاء الحاليين");
        }
        if (cap != null) {
            parts.add("الحد الأقصى للخصم " + currency + " " + number(cap));
        }
        if (capExisting != null) {
            parts.add("الحد الأقصى للخصم للعملاء الحاليين " + currency + " " + number(capExisting));
        }
        if (minOrder != null) {
            parts.add("الحد الأدنى للطلب " + currency + " " + number(minOrder));
        }
        if (mechanism != null) {
            parts.add("الآلية: " + mechanism);
        }
        return parts.isEmpty() ? null : String.join("؛ ", parts) + ".";
    }

    private static String humanize(String value) {
        String normalized = value.trim().replace('_', ' ').replace('-', ' ');
        if (normalized.isEmpty()) {
            return normalized;
        }
        return Character.toUpperCase(normalized.charAt(0)) + normalized.substring(1);
    }

    private static String number(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String scalarText(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isNumber()) {
            return value.decimalValue().toPlainString();
        }
        try {
            String text = value.asString();
            if (text == null) {
                return null;
            }
            String trimmed = text.trim();
            return trimmed.isEmpty() ? null : trimmed;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        return scalarText(node.get(field));
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        if (node == null) {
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
}
