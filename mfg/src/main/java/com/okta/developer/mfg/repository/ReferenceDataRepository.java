package com.okta.developer.mfg.repository;

import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Select-only lookups by natural key for the reference-data importer, plus the one contact-merge update it needs.
 * Every method returns an id and an empty {@link Mono} when nothing matches, so a caller can chain
 * {@code switchIfEmpty} into an insert. The generated repositories are left untouched; this class only reads the
 * tables they own and lives beside them.
 */
@Repository
public class ReferenceDataRepository {

    private final DatabaseClient db;

    public ReferenceDataRepository(R2dbcEntityTemplate template) {
        this.db = template.getDatabaseClient();
    }

    public Mono<Long> findMerchantIdBySlug(String slug) {
        return db.sql("SELECT id FROM merchant WHERE slug = :slug").bind("slug", slug).map((row, md) -> row.get(0, Long.class)).one();
    }

    public Mono<Long> findBranchIdByMerchantAndPlaceId(Long merchantId, String placeId) {
        return db.sql("SELECT id FROM branch WHERE merchant_id = :merchantId AND place_id = :placeId")
            .bind("merchantId", merchantId)
            .bind("placeId", placeId)
            .map((row, md) -> row.get(0, Long.class))
            .one();
    }

    /**
     * The nearest branch of the merchant within {@code metres} of the given point, if any. Used to recognise a row
     * that carries coordinates but no {@code place_id} as an already-registered branch.
     */
    public Mono<Long> findBranchIdByMerchantNear(Long merchantId, double latitude, double longitude, int metres) {
        return db.sql(
            "SELECT id FROM branch WHERE merchant_id = :merchantId AND ST_DWithin(" +
                "ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography, " +
                "ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :metres) ORDER BY id LIMIT 1"
        )
            .bind("merchantId", merchantId)
            .bind("lon", longitude)
            .bind("lat", latitude)
            .bind("metres", metres)
            .map((row, md) -> row.get(0, Long.class))
            .one();
    }

    public Mono<Long> findBranchIdByMerchantAndAddress(Long merchantId, String addressEn) {
        return db.sql("SELECT id FROM branch WHERE merchant_id = :merchantId AND address_en = :address ORDER BY id LIMIT 1")
            .bind("merchantId", merchantId)
            .bind("address", addressEn)
            .map((row, md) -> row.get(0, Long.class))
            .one();
    }

    public Mono<Long> findCardProductIdByIssuerAndName(String issuer, String name) {
        return db.sql("SELECT id FROM card_product WHERE issuer = :issuer AND name = :name ORDER BY id LIMIT 1")
            .bind("issuer", issuer)
            .bind("name", name)
            .map((row, md) -> row.get(0, Long.class))
            .one();
    }

    public Mono<Long> findProgrammeIdByName(String name) {
        return db.sql("SELECT id FROM membership_programme WHERE name = :name ORDER BY id LIMIT 1")
            .bind("name", name)
            .map((row, md) -> row.get(0, Long.class))
            .one();
    }

    /**
     * Fills in merchant contact details only where the row is still empty, so a later file that omits them can
     * never blank what an earlier one wrote.
     */
    public Mono<Void> touchMerchantContact(Long merchantId, String phone, String website, String appUrl) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "UPDATE merchant SET phone = coalesce(phone, :phone), website = coalesce(website, :website), " +
                    "app_url = coalesce(app_url, :appUrl) WHERE id = :id"
            )
            .bind("id", merchantId);
        spec = bindNullable(spec, "phone", phone);
        spec = bindNullable(spec, "website", website);
        spec = bindNullable(spec, "appUrl", appUrl);
        return spec.fetch().rowsUpdated().then();
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(DatabaseClient.GenericExecuteSpec spec, String name, String value) {
        return value == null ? spec.bindNull(name, String.class) : spec.bind(name, value);
    }
}
