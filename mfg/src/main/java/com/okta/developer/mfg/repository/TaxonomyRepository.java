package com.okta.developer.mfg.repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Persists and reads the taxonomy terms assigned to offers. All query SQL lives here; the write methods run in the
 * caller's reactive transaction so an offer upsert, its children and its taxonomy rows commit or roll back together.
 *
 * <p>The v1 classifier emits at most 7 assignments (3 DOMAIN + 4 OFFER_TYPE); every assignment row is inserted with
 * bound parameters, never by concatenating values into SQL.
 */
@Repository
public class TaxonomyRepository {

    private static final String TERM_COLUMNS =
        "code, dimension, COALESCE(parent_code, '') AS parent_code, label_en, label_ar, sort_order, active";
    private static final String DOMAIN_DIMENSION = "DOMAIN";
    private static final String OFFER_TYPE_DIMENSION = "OFFER_TYPE";

    private final DatabaseClient db;

    public TaxonomyRepository(DatabaseClient db) {
        this.db = db;
    }

    /** Active catalogue terms ordered for display: {@code dimension, sort_order, code}. */
    public Flux<TaxonomyTerm> findActiveTerms() {
        return db
            .sql("SELECT " + TERM_COLUMNS + " FROM taxonomy_term WHERE active = true ORDER BY dimension, sort_order, code")
            .map((row, metadata) -> mapTerm(row))
            .all();
    }

    public Mono<TaxonomyTerm> findByCode(String code) {
        return db
            .sql("SELECT " + TERM_COLUMNS + " FROM taxonomy_term WHERE code = :code")
            .bind("code", code)
            .map((row, metadata) -> mapTerm(row))
            .one();
    }

    /** True when {@code code} exists in {@code dimension} and is still active. */
    public Mono<Boolean> existsActiveCode(String code, String dimension) {
        return db
            .sql("SELECT EXISTS (SELECT 1 FROM taxonomy_term WHERE code = :code AND dimension = :dimension AND active = true)")
            .bind("code", code)
            .bind("dimension", dimension)
            .map((row, metadata) -> Boolean.TRUE.equals(row.get(0, Boolean.class)))
            .one();
    }

    /**
     * Returns {@code codes} together with every active descendant reachable through {@code parent_code}. Seed codes
     * are always kept; an empty set yields an empty set.
     */
    public Mono<Set<String>> expandWithDescendants(Set<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return Mono.just(Set.of());
        }
        String joined = codes
            .stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(code -> !code.isEmpty())
            .collect(Collectors.joining(","));
        if (joined.isEmpty()) {
            return Mono.just(Set.of());
        }
        String sql =
            "WITH RECURSIVE expanded AS (" +
                " SELECT code FROM taxonomy_term WHERE code = ANY(string_to_array(:codes, ','))" +
                " UNION" +
                " SELECT t.code FROM taxonomy_term t JOIN expanded e ON t.parent_code = e.code WHERE t.active = true" +
                ") SELECT code FROM expanded ORDER BY code";
        return db
            .sql(sql)
            .bind("codes", joined)
            .map((row, metadata) -> row.get("code", String.class))
            .all()
            .collectList()
            .map(list -> Collections.unmodifiableSet(new LinkedHashSet<>(list)));
    }

    /**
     * Completes {@code counts} with every active term of {@code dimension}, in catalogue order
     * ({@code sort_order, code}), giving terms absent from {@code counts} a count of zero.
     */
    public Mono<List<FacetEntry>> fillZeroCounts(List<FacetEntry> counts, String dimension) {
        Map<String, Long> byCode = new HashMap<>();
        if (counts != null) {
            for (FacetEntry entry : counts) {
                byCode.merge(entry.code(), entry.count(), Long::sum);
            }
        }
        return db
            .sql("SELECT code FROM taxonomy_term WHERE dimension = :dimension AND active = true ORDER BY sort_order, code")
            .bind("dimension", dimension)
            .map((row, metadata) -> row.get("code", String.class))
            .all()
            .map(code -> new FacetEntry(code, byCode.getOrDefault(code, 0L)))
            .collectList();
    }

    /**
     * Replaces the offer's taxonomy rows with {@code assignments} and stamps the offer's {@code taxonomy_version}.
     * {@code taxonomyVersion} is written to both every row's {@code taxonomy_version} column and
     * {@code offer.taxonomy_version}, so the rows and the offer header can never diverge. Runs inside the caller's
     * transaction.
     */
    public Mono<Void> replaceOfferTerms(Long offerId, List<TaxonomyAssignment> assignments, int taxonomyVersion) {
        List<TaxonomyAssignment> rows = assignments == null ? List.of() : assignments;
        return deleteOfferTerms(offerId)
            .thenMany(Flux.fromIterable(rows).concatMap(assignment -> insertOfferTerm(offerId, assignment, taxonomyVersion)))
            .then(
                db
                    .sql("UPDATE offer SET taxonomy_version = :version WHERE id = :offerId")
                    .bind("version", taxonomyVersion)
                    .bind("offerId", offerId)
                    .fetch()
                    .rowsUpdated()
                    .then()
            );
    }

    /** Removes the offer's taxonomy rows and clears {@code taxonomy_version}. Runs inside the caller's transaction. */
    public Mono<Void> clearOfferTerms(Long offerId) {
        return deleteOfferTerms(offerId).then(
            db.sql("UPDATE offer SET taxonomy_version = NULL WHERE id = :offerId").bind("offerId", offerId).fetch().rowsUpdated().then()
        );
    }

    /** The taxonomy assigned to one offer; an offer without rows yields {@link OfferTaxonomyView#empty()}. */
    public Mono<OfferTaxonomyView> findOfferTaxonomy(Long offerId) {
        if (offerId == null) {
            return Mono.just(OfferTaxonomyView.empty());
        }
        return findOfferTaxonomy(List.of(offerId)).map(views -> views.getOrDefault(offerId, OfferTaxonomyView.empty()));
    }

    /**
     * The taxonomy assigned to each requested offer. Every requested id gets an entry; offers without rows map to
     * {@link OfferTaxonomyView#empty()}.
     */
    public Mono<Map<Long, OfferTaxonomyView>> findOfferTaxonomy(Collection<Long> offerIds) {
        if (offerIds == null || offerIds.isEmpty()) {
            return Mono.just(Map.of());
        }
        List<Long> ids = offerIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Mono.just(Map.of());
        }
        return Mono.zip(loadAssignedTerms(ids).collectList(), loadAncestorPaths(ids).collectList()).map(tuple ->
            buildViews(ids, tuple.getT1(), tuple.getT2())
        );
    }

    private Mono<Void> deleteOfferTerms(Long offerId) {
        return db.sql("DELETE FROM offer_taxonomy_term WHERE offer_id = :offerId").bind("offerId", offerId).fetch().rowsUpdated().then();
    }

    private Mono<Void> insertOfferTerm(Long offerId, TaxonomyAssignment assignment, int taxonomyVersion) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO offer_taxonomy_term (offer_id, term_code, confidence, derived_by, taxonomy_version, is_primary) " +
                    "VALUES (:offerId, :termCode, :confidence, :derivedBy, :taxonomyVersion, :isPrimary)"
            )
            .bind("offerId", offerId)
            .bind("termCode", assignment.termCode())
            .bind("taxonomyVersion", taxonomyVersion)
            .bind("isPrimary", assignment.primary());
        spec =
            assignment.confidence() == null
                ? spec.bindNull("confidence", BigDecimal.class)
                : spec.bind("confidence", assignment.confidence());
        spec = assignment.derivedBy() == null ? spec.bindNull("derivedBy", String.class) : spec.bind("derivedBy", assignment.derivedBy());
        return spec.fetch().rowsUpdated().then();
    }

    private Flux<AssignedTerm> loadAssignedTerms(List<Long> ids) {
        StringBuilder sql = new StringBuilder(
            "SELECT ot.offer_id, ot.term_code, t.dimension, ot.confidence, ot.is_primary, t.sort_order " +
                "FROM offer_taxonomy_term ot JOIN taxonomy_term t ON t.code = ot.term_code WHERE ot.offer_id IN ("
        );
        appendIdPlaceholders(sql, ids);
        sql.append(") ORDER BY ot.offer_id, t.code");
        return bindIds(db.sql(sql.toString()), ids)
            .map((row, metadata) -> {
                Object confidence = row.get("confidence");
                return new AssignedTerm(
                    row.get("offer_id", Long.class),
                    row.get("term_code", String.class),
                    row.get("dimension", String.class),
                    confidence == null ? null : new BigDecimal(confidence.toString()),
                    Boolean.TRUE.equals(row.get("is_primary", Boolean.class)),
                    row.get("sort_order", Integer.class)
                );
            })
            .all();
    }

    /** Root-to-leaf code paths for every DOMAIN term assigned to the requested offers. */
    private Flux<PathStep> loadAncestorPaths(List<Long> ids) {
        StringBuilder sql = new StringBuilder(
            "WITH RECURSIVE ancestors AS (" +
                " SELECT ot.offer_id, ot.term_code AS leaf_code, t.code AS code, t.parent_code AS parent_code, 0 AS depth" +
                " FROM offer_taxonomy_term ot JOIN taxonomy_term t ON t.code = ot.term_code" +
                " WHERE ot.offer_id IN ("
        );
        appendIdPlaceholders(sql, ids);
        sql.append(") AND t.dimension = 'DOMAIN'")
            .append(" UNION ALL")
            .append(" SELECT a.offer_id, a.leaf_code, p.code, p.parent_code, a.depth + 1")
            .append(" FROM ancestors a JOIN taxonomy_term p ON p.code = a.parent_code")
            .append(") SELECT offer_id, leaf_code, code, depth FROM ancestors ORDER BY offer_id, leaf_code, depth DESC");
        return bindIds(db.sql(sql.toString()), ids)
            .map((row, metadata) ->
                new PathStep(row.get("offer_id", Long.class), row.get("leaf_code", String.class), row.get("code", String.class))
            )
            .all();
    }

    private static Map<Long, OfferTaxonomyView> buildViews(List<Long> ids, List<AssignedTerm> assigned, List<PathStep> steps) {
        Map<Long, List<AssignedTerm>> termsByOffer = new HashMap<>();
        for (AssignedTerm term : assigned) {
            termsByOffer.computeIfAbsent(term.offerId(), key -> new ArrayList<>()).add(term);
        }
        Map<Long, Map<String, List<String>>> pathsByOffer = new HashMap<>();
        for (PathStep step : steps) {
            pathsByOffer
                .computeIfAbsent(step.offerId(), key -> new HashMap<>())
                .computeIfAbsent(step.leafCode(), key -> new ArrayList<>())
                .add(step.code());
        }
        Map<Long, OfferTaxonomyView> views = new LinkedHashMap<>();
        for (Long id : ids) {
            List<AssignedTerm> terms = termsByOffer.getOrDefault(id, List.of());
            List<OfferCategoryTerm> categoryTerms = terms
                .stream()
                .filter(term -> DOMAIN_DIMENSION.equals(term.dimension()))
                .sorted(Comparator.<AssignedTerm, Boolean>comparing(AssignedTerm::primary).reversed().thenComparing(AssignedTerm::termCode))
                .map(term -> new OfferCategoryTerm(term.termCode(), term.dimension(), term.confidence(), term.primary()))
                .toList();
            Map<String, List<String>> offerPaths = pathsByOffer.getOrDefault(id, Map.of());
            List<List<String>> categoryPaths = categoryTerms
                .stream()
                .map(term -> List.copyOf(offerPaths.getOrDefault(term.code(), List.of(term.code()))))
                .toList();
            List<String> offerTypes = terms
                .stream()
                .filter(term -> OFFER_TYPE_DIMENSION.equals(term.dimension()))
                .sorted(Comparator.comparingInt(AssignedTerm::sortOrder).thenComparing(AssignedTerm::termCode))
                .map(AssignedTerm::termCode)
                .toList();
            views.put(id, new OfferTaxonomyView(categoryPaths, categoryTerms, offerTypes));
        }
        return views;
    }

    private static void appendIdPlaceholders(StringBuilder sql, List<Long> ids) {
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

    private static TaxonomyTerm mapTerm(io.r2dbc.spi.Row row) {
        String parentCode = row.get("parent_code", String.class);
        return new TaxonomyTerm(
            row.get("code", String.class),
            row.get("dimension", String.class),
            parentCode == null || parentCode.isEmpty() ? null : parentCode,
            row.get("label_en", String.class),
            row.get("label_ar", String.class),
            row.get("sort_order", Integer.class),
            Boolean.TRUE.equals(row.get("active", Boolean.class))
        );
    }

    private record AssignedTerm(long offerId, String termCode, String dimension, BigDecimal confidence, boolean primary, int sortOrder) {}

    private record PathStep(long offerId, String leafCode, String code) {}
}
