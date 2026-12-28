package com.okta.developer.mfg;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.springframework.r2dbc.core.DatabaseClient;

/**
 * Raw-SQL fixture builder shared by the browse/detail ITs. Fixtures use unique natural keys and are removed by
 * {@link TestDataCleaner#purgeAll()}; none of these helpers is used by production code.
 */
public final class Fixtures {

    private Fixtures() {}

    public static Long insertMerchant(
        DatabaseClient db,
        String slug,
        String nameEn,
        String nameAr,
        String category,
        String logo,
        String website,
        String phone,
        String appUrl
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO merchant (name_en, name_ar, slug, category, logo, website, phone, app_url) " +
                    "VALUES (:nameEn, :nameAr, :slug, :category, :logo, :website, :phone, :appUrl) RETURNING id"
            )
            .bind("nameEn", nameEn)
            .bind("slug", slug)
            .bind("category", category);
        spec = bindNullable(spec, "nameAr", nameAr, String.class);
        spec = bindNullable(spec, "logo", logo, String.class);
        spec = bindNullable(spec, "website", website, String.class);
        spec = bindNullable(spec, "phone", phone, String.class);
        spec = bindNullable(spec, "appUrl", appUrl, String.class);
        return spec.map((row, md) -> row.get(0, Long.class)).one().block();
    }

    public static Long insertBranch(
        DatabaseClient db,
        Long merchantId,
        String city,
        String addressEn,
        String addressAr,
        String hours,
        double latitude,
        double longitude
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO branch (address_en, address_ar, city, latitude, longitude, hours, merchant_id) " +
                    "VALUES (:addressEn, :addressAr, :city, :latitude, :longitude, :hours, :merchantId) RETURNING id"
            )
            .bind("city", city)
            .bind("latitude", latitude)
            .bind("longitude", longitude)
            .bind("merchantId", merchantId);
        spec = bindNullable(spec, "addressEn", addressEn, String.class);
        spec = bindNullable(spec, "addressAr", addressAr, String.class);
        spec = bindNullable(spec, "hours", hours, String.class);
        return spec.map((row, md) -> row.get(0, Long.class)).one().block();
    }

    public static Long insertCardProduct(
        DatabaseClient db,
        String issuer,
        String name,
        String network,
        String type,
        String tier,
        String imageUrl
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO card_product (issuer, name, network, type, tier, image_url) " +
                    "VALUES (:issuer, :name, :network, :type, :tier, :imageUrl) RETURNING id"
            )
            .bind("issuer", issuer)
            .bind("name", name);
        spec = bindNullable(spec, "network", network, String.class);
        spec = bindNullable(spec, "type", type, String.class);
        spec = bindNullable(spec, "tier", tier, String.class);
        spec = bindNullable(spec, "imageUrl", imageUrl, String.class);
        return spec.map((row, md) -> row.get(0, Long.class)).one().block();
    }

    public static Long insertOffer(
        DatabaseClient db,
        String offerKey,
        DatasetTier datasetTier,
        OfferStatus status,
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
        String sourceUrl,
        LocalDateTime lastVerifiedAt,
        String confidence,
        String deepLink,
        String flyerUrl,
        Integer flyerPages,
        Long merchantId,
        Long branchId
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO offer (offer_key, title_en, title_ar, summary_en, summary_ar, channel, category, " +
                    "condition, price, original_price, currency, status, source_tier, source_id, dataset_tier, source_url, " +
                    "last_verified_at, confidence, deep_link, flyer_url, flyer_pages, merchant_id, branch_id) " +
                    "VALUES (:offerKey, :titleEn, :titleAr, :summaryEn, :summaryAr, :channel, :category, " +
                    ":condition, :price, :originalPrice, :currency, :status, 'SEED', 'SEED', :datasetTier, :sourceUrl, " +
                    ":lastVerifiedAt, :confidence, :deepLink, :flyerUrl, :flyerPages, :merchantId, :branchId) " +
                    "RETURNING id"
            )
            .bind("offerKey", offerKey)
            .bind("titleEn", titleEn)
            .bind("channel", channel.name())
            .bind("category", category.name())
            .bind("status", status.name())
            .bind("datasetTier", datasetTier.name())
            .bind("sourceUrl", sourceUrl)
            .bind("lastVerifiedAt", lastVerifiedAt)
            .bind("merchantId", merchantId);
        spec = bindNullable(spec, "titleAr", titleAr, String.class);
        spec = bindNullable(spec, "summaryEn", summaryEn, String.class);
        spec = bindNullable(spec, "summaryAr", summaryAr, String.class);
        spec = bindNullable(spec, "condition", condition == null ? null : condition.name(), String.class);
        spec = bindNullable(spec, "price", price, BigDecimal.class);
        spec = bindNullable(spec, "originalPrice", originalPrice, BigDecimal.class);
        spec = bindNullable(spec, "currency", currency, String.class);
        spec = bindNullable(spec, "confidence", confidence, String.class);
        spec = bindNullable(spec, "deepLink", deepLink, String.class);
        spec = bindNullable(spec, "flyerUrl", flyerUrl, String.class);
        spec = bindNullable(spec, "flyerPages", flyerPages, Integer.class);
        spec = bindNullable(spec, "branchId", branchId, Long.class);
        return spec.map((row, md) -> row.get(0, Long.class)).one().block();
    }

    public static Long insertRule(
        DatabaseClient db,
        Long offerId,
        EligibilityKind kind,
        Long cardProductId,
        String cardIssuer,
        String cardNetwork,
        String cardType,
        Long programmeId,
        String textEn,
        String textAr
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO eligibility_rule (kind, text_en, text_ar, offer_id, card_product_id, programme_id, " +
                    "card_issuer, card_network, card_type) VALUES (:kind, :textEn, :textAr, :offerId, " +
                    ":cardProductId, :programmeId, :cardIssuer, :cardNetwork, :cardType) RETURNING id"
            )
            .bind("kind", kind.name())
            .bind("offerId", offerId);
        spec = bindNullable(spec, "textEn", textEn, String.class);
        spec = bindNullable(spec, "textAr", textAr, String.class);
        spec = bindNullable(spec, "cardProductId", cardProductId, Long.class);
        spec = bindNullable(spec, "programmeId", programmeId, Long.class);
        spec = bindNullable(spec, "cardIssuer", cardIssuer, String.class);
        spec = bindNullable(spec, "cardNetwork", cardNetwork, String.class);
        spec = bindNullable(spec, "cardType", cardType, String.class);
        return spec.map((row, md) -> row.get(0, Long.class)).one().block();
    }

    public static Long insertWindow(
        DatabaseClient db,
        Long offerId,
        LocalDateTime validFrom,
        LocalDateTime validTo,
        String daysOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        String timezone
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO offer_window (valid_from, valid_to, days_of_week, start_time, end_time, timezone, offer_id) " +
                    "VALUES (:validFrom, :validTo, :daysOfWeek, :startTime, :endTime, :timezone, :offerId) RETURNING id"
            )
            .bind("offerId", offerId);
        spec = bindNullable(spec, "validFrom", validFrom, LocalDateTime.class);
        spec = bindNullable(spec, "validTo", validTo, LocalDateTime.class);
        spec = bindNullable(spec, "daysOfWeek", daysOfWeek, String.class);
        spec = bindNullable(spec, "startTime", startTime, LocalTime.class);
        spec = bindNullable(spec, "endTime", endTime, LocalTime.class);
        spec = bindNullable(spec, "timezone", timezone, String.class);
        return spec.map((row, md) -> row.get(0, Long.class)).one().block();
    }

    public static Long merchantId(DatabaseClient db, String slug) {
        return db
            .sql("SELECT id FROM merchant WHERE slug = :slug")
            .bind("slug", slug)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
    }

    public static Long offerId(DatabaseClient db, String offerKey) {
        return db
            .sql("SELECT id FROM offer WHERE offer_key = :key")
            .bind("key", offerKey)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
    }

    public static Long cardProductId(DatabaseClient db, String issuer, String name) {
        return db
            .sql("SELECT id FROM card_product WHERE issuer = :issuer AND name = :name ORDER BY id LIMIT 1")
            .bind("issuer", issuer)
            .bind("name", name)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
    }

    private static <T> DatabaseClient.GenericExecuteSpec bindNullable(
        DatabaseClient.GenericExecuteSpec spec,
        String name,
        T value,
        Class<T> type
    ) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }
}
