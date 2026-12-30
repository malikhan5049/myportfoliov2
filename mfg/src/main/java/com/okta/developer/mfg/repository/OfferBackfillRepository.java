package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Reads stale offers for the backfill and persists their recomputed {@code dedupe_key_v2}. A row is stale when its
 * dedupe key is missing, when taxonomy is enabled and its {@code taxonomy_version} is distinct from the classifier's
 * current version, or when nearby matching is enabled and its {@code match_derived_version} is null or older than the
 * current derivation version. With a flag off the corresponding clause is omitted so those rows converge instead of
 * being selected forever.
 */
@Repository
public class OfferBackfillRepository {

    private final DatabaseClient db;

    public OfferBackfillRepository(DatabaseClient db) {
        this.db = db;
    }

    /** Selects the next batch with both optional recompute checks off (only missing dedupe keys are selected). */
    public Flux<BackfillOffer> findNextBatch(long afterId, int batchSize) {
        return findNextBatch(afterId, batchSize, false, false, 0, 0);
    }

    /** Selects the next stale offers ordered by id, loading eligibility rules and windows for the batch. */
    public Flux<BackfillOffer> findNextBatch(
        long afterId,
        int batchSize,
        boolean taxonomyEnabled,
        boolean matchingEnabled,
        int taxonomyVersion,
        int matchDerivationVersion
    ) {
        StringBuilder sql = new StringBuilder(
            "SELECT o.id, o.merchant_id, o.source_id, o.offer_key, o.category, o.channel, " +
                "o.title_en, o.title_ar, o.summary_en, o.summary_ar, o.benefit_type, o.benefit_value, o.promo_code, " +
                "o.country_code, o.market_scope, o.city_key, o.taxonomy_version, o.dedupe_key_v2, o.match_derived_version, " +
                "m.slug AS merchant_slug, m.name_en AS merchant_name_en, m.name_ar AS merchant_name_ar, " +
                "m.website AS merchant_website " +
                "FROM offer o JOIN merchant m ON m.id = o.merchant_id " +
                "WHERE o.id > :afterId AND (o.dedupe_key_v2 IS NULL"
        );
        if (taxonomyEnabled) {
            sql.append(" OR o.taxonomy_version IS DISTINCT FROM :taxonomyVersion");
        }
        if (matchingEnabled) {
            // Derivation state, not child-row presence, marks a row matching-stale: refresh records the derivation
            // version on the offer even when the extractor yields zero match terms, so no-term offers converge too.
            sql.append(" OR o.match_derived_version IS NULL OR o.match_derived_version < :matchDerivationVersion");
        }
        sql.append(") ORDER BY o.id LIMIT :batchSize");
        DatabaseClient.GenericExecuteSpec spec = db.sql(sql.toString()).bind("afterId", afterId).bind("batchSize", batchSize);
        if (taxonomyEnabled) {
            spec = spec.bind("taxonomyVersion", taxonomyVersion);
        }
        if (matchingEnabled) {
            spec = spec.bind("matchDerivationVersion", matchDerivationVersion);
        }
        return spec
            .map((row, metadata) ->
                new BaseOffer(
                    row.get("id", Long.class),
                    row.get("merchant_id", Long.class),
                    row.get("source_id", String.class),
                    row.get("offer_key", String.class),
                    enumValue(OfferCategory.class, row.get("category", String.class)),
                    enumValue(OfferChannel.class, row.get("channel", String.class)),
                    row.get("title_en", String.class),
                    row.get("title_ar", String.class),
                    row.get("summary_en", String.class),
                    row.get("summary_ar", String.class),
                    enumValue(OfferBenefitType.class, row.get("benefit_type", String.class)),
                    row.get("benefit_value", BigDecimal.class),
                    row.get("promo_code", String.class),
                    row.get("country_code", String.class),
                    row.get("market_scope", String.class),
                    row.get("city_key", String.class),
                    row.get("taxonomy_version", Integer.class),
                    row.get("dedupe_key_v2", String.class),
                    row.get("merchant_slug", String.class),
                    row.get("merchant_name_en", String.class),
                    row.get("merchant_name_ar", String.class),
                    row.get("merchant_website", String.class),
                    row.get("match_derived_version", Integer.class)
                )
            )
            .all()
            .collectList()
            .flatMapMany(bases -> {
                if (bases.isEmpty()) {
                    return Flux.empty();
                }
                List<Long> ids = bases.stream().map(BaseOffer::id).toList();
                return Mono.zip(loadRules(ids).collectList(), loadWindows(ids).collectList()).flatMapMany(tuple -> {
                    Map<Long, List<RuleRow>> rulesByOffer = new HashMap<>();
                    for (RuleRow rule : tuple.getT1()) {
                        rulesByOffer.computeIfAbsent(rule.offerId(), key -> new ArrayList<>()).add(rule);
                    }
                    Map<Long, List<WindowRow>> windowsByOffer = new HashMap<>();
                    for (WindowRow window : tuple.getT2()) {
                        windowsByOffer.computeIfAbsent(window.offerId(), key -> new ArrayList<>()).add(window);
                    }
                    return Flux.fromIterable(bases).map(base ->
                        toBackfillOffer(
                            base,
                            rulesByOffer.getOrDefault(base.id(), List.of()),
                            windowsByOffer.getOrDefault(base.id(), List.of())
                        )
                    );
                });
            });
    }

    /**
     * Persists the recomputed v2 dedupe key for one offer only while the stored key is still null. Returns the
     * number of rows updated (0 when a concurrent import set the key after the row was selected).
     */
    public Mono<Long> updateDedupeKeyV2(Long offerId, String dedupeKeyV2) {
        return db
            .sql("UPDATE offer SET dedupe_key_v2 = :dedupeKeyV2 WHERE id = :offerId AND dedupe_key_v2 IS NULL")
            .bind("dedupeKeyV2", dedupeKeyV2)
            .bind("offerId", offerId)
            .fetch()
            .rowsUpdated();
    }

    private Flux<RuleRow> loadRules(List<Long> ids) {
        StringBuilder sql = new StringBuilder(
            "SELECT r.offer_id, r.kind, r.card_product_id, r.programme_id, r.card_issuer, r.card_network, " +
                "r.card_type, cp.name AS card_product_name " +
                "FROM eligibility_rule r LEFT JOIN card_product cp ON cp.id = r.card_product_id WHERE r.offer_id IN ("
        );
        appendPlaceholders(sql, ids);
        sql.append(") ORDER BY r.offer_id, r.id");
        return bindIds(db.sql(sql.toString()), ids)
            .map((row, metadata) ->
                new RuleRow(
                    row.get("offer_id", Long.class),
                    row.get("kind", String.class),
                    row.get("card_product_id", Long.class),
                    row.get("programme_id", Long.class),
                    row.get("card_issuer", String.class),
                    row.get("card_network", String.class),
                    row.get("card_type", String.class),
                    row.get("card_product_name", String.class)
                )
            )
            .all();
    }

    private Flux<WindowRow> loadWindows(List<Long> ids) {
        StringBuilder sql = new StringBuilder(
            "SELECT offer_id, valid_from, valid_to, days_of_week, start_time, end_time FROM offer_window " + "WHERE offer_id IN ("
        );
        appendPlaceholders(sql, ids);
        sql.append(") ORDER BY offer_id, id");
        return bindIds(db.sql(sql.toString()), ids)
            .map((row, metadata) ->
                new WindowRow(
                    row.get("offer_id", Long.class),
                    row.get("valid_from", LocalDateTime.class),
                    row.get("valid_to", LocalDateTime.class),
                    row.get("days_of_week", String.class),
                    row.get("start_time", LocalTime.class),
                    row.get("end_time", LocalTime.class)
                )
            )
            .all();
    }

    private static BackfillOffer toBackfillOffer(BaseOffer base, List<RuleRow> rules, List<WindowRow> windows) {
        EligibilityKind eligibilityKind = null;
        boolean hasCardProduct = false;
        boolean hasProgramme = false;
        List<String> tokens = new ArrayList<>();
        for (RuleRow rule : rules) {
            if (eligibilityKind == null && rule.kind() != null && !rule.kind().isBlank()) {
                eligibilityKind = enumValue(EligibilityKind.class, rule.kind());
            }
            if (rule.cardProductId() != null) {
                hasCardProduct = true;
                addToken(tokens, rule.cardProductName());
            }
            if (notBlank(rule.cardIssuer()) || notBlank(rule.cardNetwork()) || notBlank(rule.cardType())) {
                hasCardProduct = true;
            }
            if (rule.programmeId() != null || "PROGRAMME".equals(rule.kind())) {
                hasProgramme = true;
            }
            addPipeTokens(tokens, rule.cardIssuer());
            addPipeTokens(tokens, rule.cardNetwork());
            addPipeTokens(tokens, rule.cardType());
        }
        tokens.sort(String::compareTo);
        String cardFingerprint = String.join("|", tokens);

        LocalDateTime minFrom = null;
        LocalDateTime maxTo = null;
        String daysOfWeek = null;
        LocalTime startTime = null;
        LocalTime endTime = null;
        for (WindowRow window : windows) {
            if (window.validFrom() != null && (minFrom == null || window.validFrom().isBefore(minFrom))) {
                minFrom = window.validFrom();
            }
            if (window.validTo() != null && (maxTo == null || window.validTo().isAfter(maxTo))) {
                maxTo = window.validTo();
            }
            if (daysOfWeek == null) {
                daysOfWeek = window.daysOfWeek();
            }
            if (startTime == null) {
                startTime = window.startTime();
            }
            if (endTime == null) {
                endTime = window.endTime();
            }
        }
        LocalDate validFrom = minFrom == null ? null : minFrom.toLocalDate();
        LocalDate validTo =
            maxTo == null ? null : LocalTime.MIDNIGHT.equals(maxTo.toLocalTime()) ? maxTo.toLocalDate().minusDays(1) : maxTo.toLocalDate();

        return new BackfillOffer(
            base.id(),
            base.merchantId(),
            base.sourceId(),
            base.offerKey(),
            base.category(),
            base.channel(),
            base.titleEn(),
            base.titleAr(),
            base.summaryEn(),
            base.summaryAr(),
            base.benefitType(),
            base.benefitValue(),
            base.promoCode(),
            eligibilityKind,
            base.countryCode(),
            base.marketScope(),
            base.cityKey(),
            validFrom,
            validTo,
            daysOfWeek,
            startTime,
            endTime,
            cardFingerprint,
            hasCardProduct,
            hasProgramme,
            base.merchantSlug(),
            base.merchantNameEn(),
            base.merchantNameAr(),
            base.merchantWebsite(),
            base.taxonomyVersion(),
            base.dedupeKeyV2(),
            base.matchDerivedVersion()
        );
    }

    private static void addPipeTokens(List<String> tokens, String raw) {
        if (raw == null || raw.isBlank()) {
            return;
        }
        for (String part : raw.split("\\|")) {
            addToken(tokens, part);
        }
    }

    private static void addToken(List<String> tokens, String raw) {
        if (raw == null) {
            return;
        }
        String token = raw.trim().toLowerCase(Locale.ROOT);
        if (!token.isEmpty()) {
            tokens.add(token);
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw) {
        return raw == null || raw.isBlank() ? null : Enum.valueOf(type, raw);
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

    private record BaseOffer(
        Long id,
        Long merchantId,
        String sourceId,
        String offerKey,
        OfferCategory category,
        OfferChannel channel,
        String titleEn,
        String titleAr,
        String summaryEn,
        String summaryAr,
        OfferBenefitType benefitType,
        BigDecimal benefitValue,
        String promoCode,
        String countryCode,
        String marketScope,
        String cityKey,
        Integer taxonomyVersion,
        String dedupeKeyV2,
        String merchantSlug,
        String merchantNameEn,
        String merchantNameAr,
        String merchantWebsite,
        Integer matchDerivedVersion
    ) {}

    private record RuleRow(
        Long offerId,
        String kind,
        Long cardProductId,
        Long programmeId,
        String cardIssuer,
        String cardNetwork,
        String cardType,
        String cardProductName
    ) {}

    private record WindowRow(
        Long offerId,
        LocalDateTime validFrom,
        LocalDateTime validTo,
        String daysOfWeek,
        LocalTime startTime,
        LocalTime endTime
    ) {}
}
