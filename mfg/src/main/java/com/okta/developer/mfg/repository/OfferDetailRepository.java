package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import io.r2dbc.spi.Row;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Read-only query for the public offer detail endpoint: one offer that is {@code ACTIVE}, has a source URL, is
 * fresh under the shared freshness predicate and inside its validity window (the same
 * {@link BranchSpatialRepository#EXPIRY_FILTER} the search applies), joined with its merchant and optional branch,
 * plus its eligibility rules and windows. Dataset tier and channel are not eligibility gates.
 */
@Repository
public class OfferDetailRepository {

    private static final String DETAIL_SQL = """
        SELECT o.id, o.offer_key, o.title_en, o.title_ar, o.summary_en, o.summary_ar,
               o.category, o.channel, o.condition, o.price, o.original_price, o.currency,
               o.flyer_url, o.flyer_pages, o.source_url, o.last_verified_at, o.last_observed_at, o.deep_link, o.confidence,
               o.promo_code, o.benefit_type, o.benefit_value, o.country_code, o.market_scope, o.city_key,
               o.source_name, o.source_license, o.source_attribution_url,
               o.affiliate_program,
               (o.affiliate_disclosure OR (o.affiliate_program IS NOT NULL AND btrim(o.affiliate_program) <> '') OR o.source_tier = 'AFFILIATE') AS affiliate_disclosure,
               m.id AS merchant_id, m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar,
               m.website AS merchant_website, m.phone AS merchant_phone, m.app_url AS merchant_app_url,
               m.logo AS merchant_logo_url,
               b.id AS branch_id, b.city AS branch_city, b.address_en AS branch_address_en,
               b.address_ar AS branch_address_ar, b.hours AS branch_hours,
               b.latitude AS branch_latitude, b.longitude AS branch_longitude
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        LEFT JOIN branch b ON b.id = o.branch_id
        WHERE o.id = :id
          AND o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
        %s
        %s
        """;

    private static final String REDIRECT_TARGET_SQL = """
        SELECT o.id, o.offer_key, o.source_url, o.deep_link,
               o.affiliate_merchant, o.affiliate_program, o.affiliate_destination_url,
               m.slug AS merchant_slug
        FROM offer o
        JOIN merchant m ON m.id = o.merchant_id
        WHERE o.id = :id
          AND o.status = 'ACTIVE'
          AND o.source_url IS NOT NULL
        %s
        %s
        """;

    private static final String RULES_SQL = """
        SELECT er.id, er.kind, er.card_product_id,
               cp.name AS card_product_name_en,
               er.card_issuer, er.card_network, er.card_type,
               er.programme_id, mp.name AS programme_name,
               er.text_en, er.text_ar
        FROM eligibility_rule er
        LEFT JOIN card_product cp ON cp.id = er.card_product_id
        LEFT JOIN membership_programme mp ON mp.id = er.programme_id
        WHERE er.offer_id = :offer_id
        ORDER BY er.id
        """;

    private static final String WINDOWS_SQL = """
        SELECT id, valid_from::date AS valid_from, valid_to::date AS valid_to,
               days_of_week, start_time, end_time, timezone
        FROM offer_window
        WHERE offer_id = :offer_id
        ORDER BY id
        """;

    private final DatabaseClient db;

    public OfferDetailRepository(DatabaseClient db) {
        this.db = db;
    }

    /**
     * Returns the servable detail for {@code id}, or empty when the offer is missing, not ACTIVE, has no source URL,
     * stale under the shared freshness predicate, or expired / not yet valid under the shared window predicate.
     */
    public Mono<OfferDetail> findServableById(Long id, int freshnessTtlDays) {
        return db
            .sql(DETAIL_SQL.formatted(BranchSpatialRepository.EXPIRY_FILTER, BranchSpatialRepository.FRESHNESS_FILTER))
            .bind("id", id)
            .bind("freshness_ttl_days", freshnessTtlDays)
            .map((row, metadata) -> detailRow(row))
            .one()
            .flatMap(row ->
                Mono.zip(
                    findEligibilityRules(id).collectList(),
                    findWindows(id).collectList(),
                    (rules, windows) -> row.toDetail(rules, windows)
                )
            );
    }

    /**
     * Minimal projection for the outbound redirect endpoint, using the same servable predicates as
     * {@link #findServableById}: ACTIVE, source URL present, fresh under the TTL and inside the validity window.
     */
    public Mono<OfferRedirectTarget> findRedirectTargetById(Long id, int freshnessTtlDays) {
        return db
            .sql(REDIRECT_TARGET_SQL.formatted(BranchSpatialRepository.EXPIRY_FILTER, BranchSpatialRepository.FRESHNESS_FILTER))
            .bind("id", id)
            .bind("freshness_ttl_days", freshnessTtlDays)
            .map((row, metadata) ->
                new OfferRedirectTarget(
                    row.get("id", Long.class),
                    row.get("offer_key", String.class),
                    row.get("source_url", String.class),
                    row.get("deep_link", String.class),
                    row.get("affiliate_merchant", String.class),
                    row.get("affiliate_program", String.class),
                    row.get("affiliate_destination_url", String.class),
                    row.get("merchant_slug", String.class)
                )
            )
            .one();
    }

    private Flux<EligibilityRuleView> findEligibilityRules(Long offerId) {
        return db
            .sql(RULES_SQL)
            .bind("offer_id", offerId)
            .map((row, metadata) -> ruleView(row))
            .all();
    }

    private Flux<OfferWindowView> findWindows(Long offerId) {
        return db
            .sql(WINDOWS_SQL)
            .bind("offer_id", offerId)
            .map((row, metadata) -> windowView(row))
            .all();
    }

    private static EligibilityRuleView ruleView(Row row) {
        String kind = row.get("kind", String.class);
        return new EligibilityRuleView(
            row.get("id", Long.class),
            kind == null ? null : EligibilityKind.valueOf(kind),
            row.get("card_product_id", Long.class),
            row.get("card_product_name_en", String.class),
            row.get("card_issuer", String.class),
            row.get("card_network", String.class),
            row.get("card_type", String.class),
            row.get("programme_id", Long.class),
            row.get("programme_name", String.class),
            row.get("text_en", String.class),
            row.get("text_ar", String.class)
        );
    }

    private static OfferWindowView windowView(Row row) {
        return new OfferWindowView(
            row.get("id", Long.class),
            row.get("valid_from", LocalDate.class),
            row.get("valid_to", LocalDate.class),
            row.get("days_of_week", String.class),
            row.get("start_time", LocalTime.class),
            row.get("end_time", LocalTime.class),
            row.get("timezone", String.class)
        );
    }

    private static OfferDetailRow detailRow(Row row) {
        String category = row.get("category", String.class);
        String channel = row.get("channel", String.class);
        String condition = row.get("condition", String.class);
        String confidence = row.get("confidence", String.class);
        String benefitTypeText = row.get("benefit_type", String.class);
        LocalDateTime verifiedAt = row.get("last_verified_at", LocalDateTime.class);
        LocalDateTime observedAt = row.get("last_observed_at", LocalDateTime.class);
        return new OfferDetailRow(
            row.get("id", Long.class),
            row.get("offer_key", String.class),
            row.get("title_en", String.class),
            row.get("title_ar", String.class),
            row.get("summary_en", String.class),
            row.get("summary_ar", String.class),
            category == null ? null : OfferCategory.valueOf(category),
            channel == null ? null : OfferChannel.valueOf(channel),
            condition == null ? null : OfferCondition.valueOf(condition),
            row.get("price", BigDecimal.class),
            row.get("original_price", BigDecimal.class),
            row.get("currency", String.class),
            row.get("flyer_url", String.class),
            row.get("flyer_pages", Integer.class),
            row.get("source_url", String.class),
            verifiedAt == null ? null : verifiedAt.toInstant(ZoneOffset.UTC),
            row.get("deep_link", String.class),
            confidence == null ? null : OfferConfidence.valueOf(confidence),
            row.get("merchant_id", Long.class),
            row.get("merchant_slug", String.class),
            row.get("merchant_name_en", String.class),
            row.get("merchant_name_ar", String.class),
            row.get("merchant_website", String.class),
            row.get("merchant_phone", String.class),
            row.get("merchant_app_url", String.class),
            row.get("merchant_logo_url", String.class),
            row.get("branch_id", Long.class),
            row.get("branch_city", String.class),
            row.get("branch_address_en", String.class),
            row.get("branch_address_ar", String.class),
            row.get("branch_hours", String.class),
            row.get("branch_latitude", Double.class),
            row.get("branch_longitude", Double.class),
            row.get("promo_code", String.class),
            benefitTypeText == null || benefitTypeText.isBlank() ? null : OfferBenefitType.valueOf(benefitTypeText.trim()),
            row.get("benefit_value", BigDecimal.class),
            row.get("country_code", String.class),
            row.get("market_scope", String.class),
            row.get("city_key", String.class),
            row.get("source_name", String.class),
            row.get("source_license", String.class),
            row.get("source_attribution_url", String.class),
            observedAt == null ? null : observedAt.toInstant(ZoneOffset.UTC),
            row.get("affiliate_program", String.class),
            Boolean.TRUE.equals(row.get("affiliate_disclosure", Boolean.class))
        );
    }

    private record OfferDetailRow(
        Long id,
        String offerKey,
        String titleEn,
        String titleAr,
        String summaryEn,
        String summaryAr,
        OfferCategory category,
        OfferChannel channel,
        OfferCondition condition,
        BigDecimal price,
        BigDecimal originalPrice,
        String currency,
        String flyerUrl,
        Integer flyerPages,
        String sourceUrl,
        java.time.Instant lastVerifiedAt,
        String deepLink,
        OfferConfidence confidence,
        Long merchantId,
        String merchantSlug,
        String merchantNameEn,
        String merchantNameAr,
        String merchantWebsite,
        String merchantPhone,
        String merchantAppUrl,
        String merchantLogoUrl,
        Long branchId,
        String branchCity,
        String branchAddressEn,
        String branchAddressAr,
        String branchHours,
        Double branchLatitude,
        Double branchLongitude,
        String promoCode,
        OfferBenefitType benefitType,
        BigDecimal benefitValue,
        String countryCode,
        String marketScope,
        String cityKey,
        String sourceName,
        String sourceLicense,
        String sourceAttributionUrl,
        java.time.Instant lastObservedAt,
        String affiliateProgram,
        boolean affiliateDisclosure
    ) {
        OfferDetail toDetail(List<EligibilityRuleView> rules, List<OfferWindowView> windows) {
            return new OfferDetail(
                id,
                offerKey,
                titleEn,
                titleAr,
                summaryEn,
                summaryAr,
                category,
                channel,
                condition,
                price,
                originalPrice,
                currency,
                flyerUrl,
                flyerPages,
                sourceUrl,
                lastVerifiedAt,
                deepLink,
                confidence,
                merchantId,
                merchantSlug,
                merchantNameEn,
                merchantNameAr,
                merchantWebsite,
                merchantPhone,
                merchantAppUrl,
                merchantLogoUrl,
                branchId,
                branchCity,
                branchAddressEn,
                branchAddressAr,
                branchHours,
                branchLatitude,
                branchLongitude,
                rules,
                windows,
                promoCode,
                benefitType,
                benefitValue,
                countryCode,
                marketScope,
                cityKey,
                sourceName,
                sourceLicense,
                sourceAttributionUrl,
                lastObservedAt,
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                "NONE",
                null,
                affiliateProgram,
                affiliateDisclosure
            );
        }
    }
}
