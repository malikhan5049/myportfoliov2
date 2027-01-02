package com.okta.developer.mfg.repository;

import java.util.Optional;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Reads and upserts the brand registry and its normalised aliases. */
@Repository
public class BrandRepository {

    private static final String BRAND_COLUMNS =
        "brand_key, canonical_name_en, canonical_name_ar, category_code, active";
    private static final String ALIAS_COLUMNS =
        "brand_key, alias_norm, locale, match_type, priority";

    private final DatabaseClient db;

    public BrandRepository(DatabaseClient db) {
        this.db = db;
    }

    public Flux<BrandRow> findAllBrands() {
        return db
            .sql("SELECT " + BRAND_COLUMNS + " FROM brand_registry ORDER BY brand_key")
            .map((row, metadata) -> mapBrand(row))
            .all();
    }

    /** All aliases ordered by priority ascending (nulls last), then brand key, alias and locale. */
    public Flux<BrandAliasRow> findAllAliases() {
        return db
            .sql("SELECT " + ALIAS_COLUMNS + " FROM brand_alias ORDER BY priority ASC NULLS LAST, brand_key, alias_norm, locale")
            .map((row, metadata) -> mapAlias(row))
            .all();
    }

    /** Inserts or updates a brand registry row keyed by {@code brand_key}. */
    public Mono<Void> upsertBrand(BrandRow row) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO brand_registry (brand_key, canonical_name_en, canonical_name_ar, category_code, active) " +
                    "VALUES (:brandKey, :canonicalNameEn, :canonicalNameAr, :categoryCode, :active) " +
                    "ON CONFLICT (brand_key) DO UPDATE SET canonical_name_en = EXCLUDED.canonical_name_en, " +
                    "canonical_name_ar = EXCLUDED.canonical_name_ar, category_code = EXCLUDED.category_code, " +
                    "active = EXCLUDED.active"
            )
            .bind("brandKey", row.brandKey())
            .bind("canonicalNameEn", row.canonicalNameEn())
            .bind("active", row.active());
        spec = bindNullable(spec, "canonicalNameAr", row.canonicalNameAr());
        spec = bindNullable(spec, "categoryCode", row.categoryCode());
        return spec.fetch().rowsUpdated().then();
    }

    /** Inserts or updates a brand alias keyed by {@code (brand_key, alias_norm, locale)}. */
    public Mono<Void> upsertAlias(BrandAliasRow row) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO brand_alias (brand_key, alias_norm, locale, match_type, priority) " +
                    "VALUES (:brandKey, :aliasNorm, :locale, :matchType, :priority) " +
                    "ON CONFLICT (brand_key, alias_norm, locale) DO UPDATE SET match_type = EXCLUDED.match_type, " +
                    "priority = EXCLUDED.priority"
            )
            .bind("brandKey", row.brandKey())
            .bind("aliasNorm", row.aliasNorm())
            .bind("locale", row.locale())
            .bind("priority", row.priority());
        spec = bindNullable(spec, "matchType", row.matchType());
        return spec.fetch().rowsUpdated().then();
    }

    /** The brand row for {@code brandKey}, or {@link Optional#empty()} when absent. */
    public Mono<Optional<BrandRow>> findBrand(String brandKey) {
        if (brandKey == null || brandKey.isBlank()) {
            return Mono.just(Optional.empty());
        }
        return db
            .sql("SELECT " + BRAND_COLUMNS + " FROM brand_registry WHERE brand_key = :brandKey")
            .bind("brandKey", brandKey)
            .map((row, metadata) -> Optional.of(mapBrand(row)))
            .one()
            .defaultIfEmpty(Optional.empty());
    }

    private static BrandRow mapBrand(io.r2dbc.spi.Row row) {
        return new BrandRow(
            row.get("brand_key", String.class),
            row.get("canonical_name_en", String.class),
            row.get("canonical_name_ar", String.class),
            row.get("category_code", String.class),
            Boolean.TRUE.equals(row.get("active", Boolean.class))
        );
    }

    private static BrandAliasRow mapAlias(io.r2dbc.spi.Row row) {
        Integer priority = row.get("priority", Integer.class);
        return new BrandAliasRow(
            row.get("brand_key", String.class),
            row.get("alias_norm", String.class),
            row.get("locale", String.class),
            row.get("match_type", String.class),
            priority == null ? 0 : priority
        );
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
        DatabaseClient.GenericExecuteSpec spec,
        String name,
        String value
    ) {
        return value == null ? spec.bindNull(name, String.class) : spec.bind(name, value);
    }
}
