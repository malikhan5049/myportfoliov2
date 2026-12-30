package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.util.BrandNormalizer;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Persists and reads the derived offer brand, match terms and merchant brand key. */
@Repository
public class OfferMatchRepository {

    private final DatabaseClient db;

    public OfferMatchRepository(DatabaseClient db) {
        this.db = db;
    }

    public Mono<Void> replaceOfferBrands(Long offerId, List<OfferBrandRow> rows) {
        if (offerId == null) {
            return Mono.empty();
        }
        List<OfferBrandRow> safeRows = rows == null ? List.of() : rows;
        return db
            .sql("DELETE FROM offer_brand WHERE offer_id = :offerId")
            .bind("offerId", offerId)
            .fetch()
            .rowsUpdated()
            .thenMany(Flux.fromIterable(safeRows).concatMap(row -> insertOfferBrand(offerId, row)))
            .then();
    }

    public Mono<Void> replaceOfferMatchTerms(Long offerId, List<OfferMatchTermRow> rows) {
        if (offerId == null) {
            return Mono.empty();
        }
        List<OfferMatchTermRow> safeRows = rows == null ? List.of() : rows;
        return db
            .sql("DELETE FROM offer_match_term WHERE offer_id = :offerId")
            .bind("offerId", offerId)
            .fetch()
            .rowsUpdated()
            .thenMany(Flux.fromIterable(safeRows).concatMap(row -> insertOfferMatchTerm(offerId, row)))
            .then();
    }

    /** Records that the offer's match derivation for {@code version} completed, even when no terms were produced. */
    public Mono<Void> markMatchDerived(Long offerId, int version) {
        if (offerId == null) {
            return Mono.empty();
        }
        return db
            .sql("UPDATE offer SET match_derived_version = :version WHERE id = :offerId")
            .bind("version", version)
            .bind("offerId", offerId)
            .fetch()
            .rowsUpdated()
            .then();
    }

    public Mono<Void> updateMerchantBrandKey(Long merchantId, String brandKey) {
        if (merchantId == null) {
            return Mono.empty();
        }
        DatabaseClient.GenericExecuteSpec spec = db
            .sql("UPDATE merchant SET brand_key = :brandKey WHERE id = :merchantId")
            .bind("merchantId", merchantId);
        spec = brandKey == null ? spec.bindNull("brandKey", String.class) : spec.bind("brandKey", brandKey);
        return spec.fetch().rowsUpdated().then();
    }

    public Mono<OfferMatchProfile> findProfile(Long offerId) {
        if (offerId == null) {
            return Mono.just(new OfferMatchProfile(null, null, null, null, List.of()));
        }
        return findProfiles(List.of(offerId)).map(profiles -> profiles.get(offerId));
    }

    public Mono<Map<Long, OfferMatchProfile>> findProfiles(Collection<Long> offerIds) {
        if (offerIds == null || offerIds.isEmpty()) {
            return Mono.just(Map.of());
        }
        List<Long> ids = offerIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Mono.just(Map.of());
        }
        return Mono.zip(loadBases(ids).collectList(), loadTerms(ids).collectList()).map(tuple ->
            buildProfiles(ids, tuple.getT1(), tuple.getT2())
        );
    }

    private Flux<BaseRow> loadBases(List<Long> ids) {
        StringBuilder sql = new StringBuilder(
            "SELECT o.id AS offer_id, m.website AS merchant_website, " +
                "ob.brand_key AS brand_key, br.category_code AS brand_category_code " +
                "FROM offer o JOIN merchant m ON m.id = o.merchant_id " +
                "LEFT JOIN LATERAL (SELECT ob.brand_key FROM offer_brand ob WHERE ob.offer_id = o.id " +
                "ORDER BY ob.confidence DESC NULLS LAST, ob.brand_key ASC LIMIT 1) ob ON TRUE " +
                "LEFT JOIN brand_registry br ON br.brand_key = ob.brand_key WHERE o.id IN ("
        );
        appendPlaceholders(sql, ids);
        sql.append(")");
        return bindIds(db.sql(sql.toString()), ids)
            .map((row, md) ->
                new BaseRow(
                    row.get("offer_id", Long.class),
                    row.get("merchant_website", String.class),
                    row.get("brand_key", String.class),
                    row.get("brand_category_code", String.class)
                )
            )
            .all();
    }

    private Flux<TermWithOffer> loadTerms(List<Long> ids) {
        StringBuilder sql = new StringBuilder(
            "SELECT offer_id, term_norm, term_type, weight, source_field FROM offer_match_term WHERE offer_id IN ("
        );
        appendPlaceholders(sql, ids);
        sql.append(") ORDER BY offer_id, weight DESC NULLS LAST, term_type, term_norm");
        return bindIds(db.sql(sql.toString()), ids)
            .map((row, md) -> {
                Integer weight = row.get("weight", Integer.class);
                return new TermWithOffer(
                    row.get("offer_id", Long.class),
                    new OfferMatchTermRow(
                        row.get("term_norm", String.class),
                        row.get("term_type", String.class),
                        weight == null ? 0 : weight,
                        row.get("source_field", String.class)
                    )
                );
            })
            .all();
    }

    private static Map<Long, OfferMatchProfile> buildProfiles(List<Long> ids, List<BaseRow> bases, List<TermWithOffer> terms) {
        Map<Long, BaseRow> baseById = new HashMap<>();
        for (BaseRow base : bases) {
            baseById.put(base.offerId(), base);
        }
        Map<Long, List<OfferMatchTermRow>> termsByOffer = new HashMap<>();
        for (TermWithOffer term : terms) {
            termsByOffer.computeIfAbsent(term.offerId(), key -> new ArrayList<>()).add(term.row());
        }
        Map<Long, OfferMatchProfile> profiles = new LinkedHashMap<>();
        for (Long id : ids) {
            BaseRow base = baseById.get(id);
            String host = base == null ? "" : BrandNormalizer.websiteHost(base.merchantWebsite());
            profiles.put(
                id,
                new OfferMatchProfile(
                    id,
                    base == null ? null : base.brandKey(),
                    base == null ? null : base.brandCategoryCode(),
                    host.isEmpty() ? null : host,
                    List.copyOf(termsByOffer.getOrDefault(id, List.of()))
                )
            );
        }
        return profiles;
    }

    private Mono<Void> insertOfferBrand(Long offerId, OfferBrandRow row) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql("INSERT INTO offer_brand (offer_id, brand_key, evidence, confidence) VALUES (:offerId, :brandKey, :evidence, :confidence)")
            .bind("offerId", offerId)
            .bind("brandKey", row.brandKey());
        spec = row.evidence() == null ? spec.bindNull("evidence", String.class) : spec.bind("evidence", row.evidence());
        spec = row.confidence() == null ? spec.bindNull("confidence", BigDecimal.class) : spec.bind("confidence", row.confidence());
        return spec.fetch().rowsUpdated().then();
    }

    private Mono<Void> insertOfferMatchTerm(Long offerId, OfferMatchTermRow row) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO offer_match_term (offer_id, term_norm, term_type, weight, source_field) " +
                    "VALUES (:offerId, :termNorm, :termType, :weight, :sourceField)"
            )
            .bind("offerId", offerId)
            .bind("termNorm", row.termNorm())
            .bind("termType", row.termType())
            .bind("weight", row.weight());
        spec = row.sourceField() == null ? spec.bindNull("sourceField", String.class) : spec.bind("sourceField", row.sourceField());
        return spec.fetch().rowsUpdated().then();
    }

    private static void appendPlaceholders(StringBuilder sql, List<Long> ids) {
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append(":id").append(i);
        }
    }

    private static DatabaseClient.GenericExecuteSpec bindIds(DatabaseClient.GenericExecuteSpec spec, List<Long> ids) {
        for (int i = 0; i < ids.size(); i++) {
            spec = spec.bind("id" + i, ids.get(i));
        }
        return spec;
    }

    private record BaseRow(long offerId, String merchantWebsite, String brandKey, String brandCategoryCode) {}

    private record TermWithOffer(long offerId, OfferMatchTermRow row) {}
}
