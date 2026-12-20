package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.EligibilityRule;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.EligibilityRuleRepository;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.repository.OfferLifecycleRepository;
import com.okta.developer.mfg.repository.OfferRepository;
import com.okta.developer.mfg.repository.ReferenceDataRepository;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Upserts the offers an adapter yields, replacing each offer's window and eligibility rule instead of appending to
 * them.
 *
 * <p>The identity of an offer is {@code (source_tier, offer_key)}, backed by a unique index: a second run over the
 * same file updates every row and creates none. Nothing here deletes an offer - a key missing from a run is withdrawn
 * within the source tiers that run accepted - and nothing here writes {@code external_id}, which is not part of the
 * CSV contract. The CSV now owns the {@code flyer_url}/{@code flyer_pages} and dataset tier columns.
 *
 * <p>Rows are processed sequentially, never in parallel: a row's children need its id, and the duplicate check is
 * only meaningful against the rows accepted before it. The unit of atomicity is one offer, deliberately not the
 * file - a crash mid-run leaves every committed row valid and the next run completes the rest.
 *
 * <p>A CSV {@code card_key} is an in-file identity, not a database key: {@code card_product} has no
 * {@code card_key} column. It is translated through {@code card-products.csv} to {@code (issuer, name_en)} and then
 * to an id. On a {@code CORE} row an unknown key or programme is rejected; on a {@code BACKGROUND} row it is
 * reported as a warning and the link is omitted so the row still imports with its text rule.
 */
@Service
public class OfferImportService {

    private static final String CURRENT_CURRENCY = "SAR";
    private static final String DEFAULT_TIMEZONE = "Asia/Riyadh";

    private final BranchRegistryService registry;
    private final ReferenceDataRepository reference;
    private final OfferRepository offers;
    private final EligibilityRuleRepository rules;
    private final LifecycleLockRepository locks;
    private final OfferLifecycleRepository lifecycle;
    private final DatabaseClient db;
    private final TransactionalOperator tx;
    private final Path referenceDirectory;

    public OfferImportService(
        BranchRegistryService registry,
        ReferenceDataRepository reference,
        OfferRepository offers,
        EligibilityRuleRepository rules,
        LifecycleLockRepository locks,
        OfferLifecycleRepository lifecycle,
        R2dbcEntityTemplate template,
        TransactionalOperator tx,
        @Value("${mfg.import.dir:}") String importDirectory
    ) {
        this.registry = registry;
        this.reference = reference;
        this.offers = offers;
        this.rules = rules;
        this.locks = locks;
        this.lifecycle = lifecycle;
        this.db = template.getDatabaseClient();
        this.tx = tx;
        // Null means "unset": the key index then comes from the classpath copy of the same CSVs, so a packaged
        // application resolves it without a build-time relative path.
        this.referenceDirectory = isBlank(importDirectory) ? null : Path.of(importDirectory);
    }

    public Mono<ImportReport> importOffers(SourceAdapter adapter) {
        // One run at a time across every instance: the whole read-transform-write-withdraw pass holds the
        // session lock, released on completion, error or cancellation.
        return Mono.usingWhen(
            locks.acquire(LifecycleLockRepository.IMPORT_LOCK_KEY),
            lock ->
                Mono.defer(() -> {
                    Run run = new Run();
                    return loadKeyIndex()
                        .flatMapMany(index -> adapter.fetch().concatMap(row -> apply(row, index, run)))
                        .then(Mono.defer(() -> withdrawMissing(run)))
                        .then(Mono.fromSupplier(run::report));
                }),
            locks::release
        );
    }

    private Mono<Void> apply(SourceRow row, ReferenceKeyIndex index, Run run) {
        run.rowsRead++;
        if (row instanceof SourceRow.Rejected rejected) {
            // A rejected row is still a row of this file: its key must survive the withdrawal pass below, which
            // only asks whether the key was present, not whether it imported.
            run.present(rejected.sourceTier(), rejected.offerKey());
            run.reject(rejected.rowNumber(), rejected.offerKey(), rejected.reasons());
            return Mono.empty();
        }
        SourceRow.Valid valid = (SourceRow.Valid) row;
        OfferDraft draft = valid.draft();
        String identity = draft.sourceTier() + "|" + draft.offerKey();
        if (run.seen.contains(identity)) {
            run.reject(row.rowNumber(), draft.offerKey(), List.of("duplicate (source_tier, offer_key) in this run"));
            return Mono.empty();
        }
        return resolve(draft, index).flatMap(resolved -> {
            if (!resolved.reasons().isEmpty()) {
                run.present(draft.sourceTier(), draft.offerKey());
                run.reject(row.rowNumber(), draft.offerKey(), resolved.reasons());
                return Mono.empty();
            }
            run.accept(draft);
            return persist(draft, resolved, valid.warnings(), run);
        });
    }

    /**
     * Resolves the reference rows a draft points at. On a CORE row a missing card product or programme is a
     * rejection: a demo offer whose rule points at nothing would silently widen the offer to every customer. On a
     * BACKGROUND row the same defect warns and the unresolved link is omitted, keeping the rule text-only.
     *
     * <p>Package-private so the key index can be exercised against a draft without a database.
     */
    Mono<Resolved> resolve(OfferDraft draft, ReferenceKeyIndex index) {
        List<String> reasons = new ArrayList<>();
        List<WarningCode> warnings = new ArrayList<>();
        // Re-asserted here, not only in the CSV adapter: a hand-built adapter can bypass the adapter's checks,
        // and an offer without either field is unservable, so it must never reach the database.
        if (draft.sourceUrl() == null || isBlank(draft.sourceUrl().toString())) {
            reasons.add("source_url is required");
        }
        if (draft.lastVerifiedAt() == null) {
            reasons.add("last_verified_at is required");
        }
        boolean core = draft.datasetTier() == DatasetTier.CORE;
        List<String> cardKeys = draft.cardKeys() == null ? List.of() : draft.cardKeys();
        return Flux
            .fromIterable(cardKeys)
            .concatMap(cardKey -> resolveCardProduct(cardKey, index, core, reasons, warnings))
            .collectList()
            .flatMap(cardProductIds ->
                resolveProgramme(draft, index, core, reasons, warnings)
                    .map(Optional::of)
                    .defaultIfEmpty(Optional.empty())
                    .map(programmeId -> new Resolved(
                        cardProductIds,
                        programmeId.orElse(null),
                        List.copyOf(reasons),
                        List.copyOf(warnings)
                    ))
            );
    }

    private Mono<Long> resolveCardProduct(
        String cardKey,
        ReferenceKeyIndex index,
        boolean core,
        List<String> reasons,
        List<WarningCode> warnings
    ) {
        String reason = "card key '" + cardKey + "' is not in card-products.csv";
        ReferenceKeyIndex.CardRef ref = index.cards().get(cardKey);
        if (ref == null) {
            unresolvedCardKey(core, reason, reasons, warnings);
            return Mono.empty();
        }
        // Only resolve when the key and the row it names resolve: the registry importer keeps the two in step, so
        // an unreachable row means the file names a product the database does not have.
        return reference
            .findCardProductIdByIssuerAndName(ref.issuer(), ref.name())
            .switchIfEmpty(Mono.defer(() -> {
                unresolvedCardKey(core, reason, reasons, warnings);
                return Mono.empty();
            }));
    }

    private static void unresolvedCardKey(boolean core, String reason, List<String> reasons, List<WarningCode> warnings) {
        if (core) {
            reasons.add(reason);
        } else {
            warnings.add(WarningCode.UNKNOWN_CARD_KEY);
        }
    }

    private Mono<Long> resolveProgramme(
        OfferDraft draft,
        ReferenceKeyIndex index,
        boolean core,
        List<String> reasons,
        List<WarningCode> warnings
    ) {
        if (draft.eligibilityKind() != EligibilityKind.PROGRAMME) {
            return Mono.empty();
        }
        if (isBlank(draft.programmeKey())) {
            reasons.add("programme_key is required when eligibility_kind is PROGRAMME");
            return Mono.empty();
        }
        String reason = "programme key '" + draft.programmeKey() + "' is not in membership-programmes.csv";
        String name = index.programmes().get(draft.programmeKey());
        if (name == null) {
            unresolvedProgrammeKey(core, reason, reasons, warnings);
            return Mono.empty();
        }
        return reference
            .findProgrammeIdByName(name)
            .switchIfEmpty(Mono.defer(() -> {
                unresolvedProgrammeKey(core, reason, reasons, warnings);
                return Mono.empty();
            }));
    }

    private static void unresolvedProgrammeKey(boolean core, String reason, List<String> reasons, List<WarningCode> warnings) {
        if (core) {
            reasons.add(reason);
        } else {
            warnings.add(WarningCode.UNKNOWN_PROGRAMME_KEY);
        }
    }

    private Mono<Void> persist(OfferDraft draft, Resolved resolved, List<WarningCode> adapterWarnings, Run run) {
        Instant verifiedAt = draft.lastVerifiedAt().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant seenAt = Instant.now();
        MerchantFacts merchant = new MerchantFacts(
            draft.merchantSlug(),
            draft.merchantNameEn(),
            draft.merchantNameAr(),
            draft.category(),
            draft.phone(),
            draft.website(),
            draft.appUrl()
        );
        return registry
            .upsertMerchant(merchant)
            .flatMap(merchantId ->
                resolveBranch(draft, merchantId, verifiedAt)
                    .map(Optional::of)
                    .defaultIfEmpty(Optional.empty())
                    .flatMap(branchId ->
                        // The offer upsert and its child replacement are one unit: a failure in either leaves no
                        // new offer behind and keeps an existing offer's previous window and rule intact.
                        tx.transactional(
                            upsert(draft, merchantId, branchId.orElse(null), verifiedAt, seenAt, run)
                                .flatMap(offer -> replaceChildren(offer, draft, resolved, adapterWarnings, run))
                        )
                    )
            );
    }

    /** A row without coordinates is merchant-wide: it has no branch, and no branch means it serves no radius. */
    private Mono<Long> resolveBranch(OfferDraft draft, Long merchantId, Instant verifiedAt) {
        boolean placeable = !isBlank(draft.city()) && draft.latitude() != null && draft.longitude() != null;
        if (!placeable) {
            return Mono.empty();
        }
        return registry.upsertBranch(
            new BranchFacts(
                merchantId,
                draft.city(),
                draft.addressEn(),
                draft.addressAr(),
                draft.latitude(),
                draft.longitude(),
                null,
                null,
                verifiedAt
            )
        );
    }

    private Mono<Offer> upsert(OfferDraft draft, Long merchantId, Long branchId, Instant verifiedAt, Instant seenAt, Run run) {
        return findOfferId(draft.sourceTier(), draft.offerKey())
            .flatMap(offers::findById)
            .map(Optional::of)
            .defaultIfEmpty(Optional.empty())
            .flatMap(existing -> {
                Offer offer;
                OfferStatus previousStatus;
                if (existing.isPresent()) {
                    offer = existing.get();
                    previousStatus = offer.getStatus();
                    run.updated++;
                } else {
                    offer = new Offer().currency(CURRENT_CURRENCY);
                    previousStatus = null;
                    run.created++;
                }
                applyDraft(offer, draft, merchantId, branchId, verifiedAt);
                offer.setLastSeenAt(seenAt);
                // An accepted row is live again: any earlier withdrawal or expiry stamp no longer applies.
                offer.setExpiredAt(null);
                offer.setWithdrawnAt(null);
                return offers.save(offer).flatMap(saved -> recordImported(saved, previousStatus, seenAt));
            });
    }

    /**
     * Records an import transition for a new offer ({@code null -> ACTIVE}) or a reactivated one
     * ({@code previous -> ACTIVE}); re-importing an already-ACTIVE offer is a plain update and adds no history row.
     */
    private Mono<Offer> recordImported(Offer saved, OfferStatus previousStatus, Instant seenAt) {
        if (previousStatus == OfferStatus.ACTIVE) {
            return Mono.just(saved);
        }
        return lifecycle
            .appendStatusHistory(
                saved.getId(),
                previousStatus,
                OfferStatus.ACTIVE,
                OfferLifecycleRepository.REASON_IMPORT,
                seenAt
            )
            .thenReturn(saved);
    }

    private void applyDraft(Offer offer, OfferDraft draft, Long merchantId, Long branchId, Instant verifiedAt) {
        offer.setOfferKey(draft.offerKey());
        offer.setTitleEn(draft.titleEn());
        offer.setTitleAr(blankToNull(draft.titleAr()));
        offer.setSummaryEn(draft.summaryEn());
        offer.setSummaryAr(blankToNull(draft.summaryAr()));
        offer.setChannel(draft.channel());
        offer.setCategory(draft.category());
        offer.setCondition(draft.condition());
        offer.setPrice(draft.priceSar());
        offer.setOriginalPrice(draft.originalPriceSar());
        offer.setStatus(OfferStatus.ACTIVE);
        offer.setSourceTier(draft.sourceTier());
        offer.setDatasetTier(draft.datasetTier() == null ? DatasetTier.BACKGROUND : draft.datasetTier());
        offer.setSourceUrl(draft.sourceUrl().toString());
        offer.setLastVerifiedAt(verifiedAt);
        offer.setConfidence(draft.confidence());
        offer.setDeepLink(draft.deepLink());
        offer.setFlyerUrl(blankToNull(draft.flyerUrl()));
        offer.setFlyerPages(draft.flyerPages());
        offer.setMerchantId(merchantId);
        offer.setBranchId(branchId);
    }

    private Mono<Void> replaceChildren(
        Offer offer,
        OfferDraft draft,
        Resolved resolved,
        List<WarningCode> adapterWarnings,
        Run run
    ) {
        // Runs inside the per-offer transaction opened in persist: deleting the old children and inserting the new
        // ones rolls back with the offer upsert, so a failure never leaves the offer with no window (which
        // EXPIRY_FILTER would read as always valid).
        return db
            .sql("DELETE FROM offer_window WHERE offer_id = :id")
            .bind("id", offer.getId())
            .fetch()
            .rowsUpdated()
            .then(db.sql("DELETE FROM eligibility_rule WHERE offer_id = :id").bind("id", offer.getId()).fetch().rowsUpdated())
            .then(insertWindow(offer, draft))
            .then(insertEligibilityRule(offer, draft, resolved))
            .then(Mono.<Void>fromRunnable(() -> run.warn(draft, resolved, adapterWarnings)));
    }

    // `valid_from`/`valid_to` are `timestamp without time zone`, and Spring renders an `Instant` through the JVM
    // zone - binding the UTC wall clock explicitly is what keeps a +03 dev host and a UTC container storing the same value.
    private Mono<Void> insertWindow(Offer offer, OfferDraft draft) {
        if (!hasWindow(draft)) {
            return Mono.empty();
        }
        // The stated day is inclusive, so the stored end is the following midnight - an exclusive boundary.
        LocalDateTime validFrom = draft.validFrom() == null ? null : draft.validFrom().atStartOfDay();
        LocalDateTime validTo = draft.validTo() == null ? null : draft.validTo().plusDays(1).atStartOfDay();
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO offer_window (offer_id, valid_from, valid_to, days_of_week, start_time, end_time, timezone) " +
                    "VALUES (:offerId, :validFrom, :validTo, :daysOfWeek, :startTime, :endTime, :timezone)"
            )
            .bind("offerId", offer.getId());
        spec = bindNullable(spec, "validFrom", validFrom, LocalDateTime.class);
        spec = bindNullable(spec, "validTo", validTo, LocalDateTime.class);
        spec = bindNullable(
            spec,
            "daysOfWeek",
            draft.daysOfWeek() == null || draft.daysOfWeek().isEmpty() ? null : String.join("|", draft.daysOfWeek()),
            String.class
        );
        spec = bindNullable(spec, "startTime", draft.startTime(), LocalTime.class);
        spec = bindNullable(spec, "endTime", draft.endTime(), LocalTime.class);
        spec = spec.bind("timezone", isBlank(draft.timezone()) ? DEFAULT_TIMEZONE : draft.timezone());
        return spec.fetch().rowsUpdated().then();
    }

    private static <T> DatabaseClient.GenericExecuteSpec bindNullable(
        DatabaseClient.GenericExecuteSpec spec,
        String name,
        T value,
        Class<T> type
    ) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }

    /**
     * Inserts one rule per card product a {@code card_keys} list resolved to: {@code eligibility_rule} holds a
     * single {@code card_product_id}, so a second key must have a row of its own or the search filter on it finds
     * nothing. The keyless case keeps its one rule with a null card product - that is what the warning reports.
     */
    private Mono<Void> insertEligibilityRule(Offer offer, OfferDraft draft, Resolved resolved) {
        List<EligibilityRule> newRules = new ArrayList<>();
        if (draft.eligibilityKind() == EligibilityKind.CARD && !resolved.cardProductIds().isEmpty()) {
            for (Long cardProductId : resolved.cardProductIds()) {
                EligibilityRule rule = baseRule(offer, draft);
                rule.setCardProductId(cardProductId);
                newRules.add(rule);
            }
        } else {
            EligibilityRule rule = baseRule(offer, draft);
            if (draft.eligibilityKind() == EligibilityKind.PROGRAMME) {
                rule.setProgrammeId(resolved.programmeId());
            }
            newRules.add(rule);
        }
        return Flux.fromIterable(newRules).concatMap(rules::save).then();
    }

    private static EligibilityRule baseRule(Offer offer, OfferDraft draft) {
        EligibilityRule rule = new EligibilityRule()
            .kind(draft.eligibilityKind())
            .textEn(draft.eligibilityTextEn())
            .textAr(blankToNull(draft.eligibilityTextAr()));
        rule.setOfferId(offer.getId());
        rule.setCardIssuer(joinPipeList(draft.cardIssuers()));
        rule.setCardNetwork(joinPipeList(draft.cardNetworks()));
        rule.setCardType(joinPipeList(draft.cardTypes()));
        return rule;
    }

    private static String joinPipeList(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return null;
        }
        return String.join("|", tokens);
    }

    /**
     * Withdraws, per source tier that this run actually accepted rows for, every ACTIVE offer of that tier whose key
     * was not present in the run. Presence is wider than acceptance: a row that was rejected still names an offer,
     * and the report shows that rejection, so reading its key as absent would withdraw the last good copy of an offer
     * nobody asked to remove. A tier with no accepted row is not in {@link Run#acceptedByTier()} and is never
     * touched - a tier appearing only through rejected rows withdraws nothing: importing SEED rows cannot withdraw
     * an AFFILIATE offer, and an empty file is not an instruction to empty the catalogue. Nothing is deleted - a
     * withdrawn row keeps its window, rule and verification data, and a key that reappears is set back to ACTIVE by
     * the upsert.
     */
    private Mono<Void> withdrawMissing(Run run) {
        return Flux
            .fromIterable(run.acceptedByTier.entrySet())
            .concatMap(entry -> withdrawTier(entry.getKey(), run.presentIn(entry.getKey()), run))
            .then();
    }

    private Mono<Void> withdrawTier(SourceTier tier, Set<String> seenKeys, Run run) {
        Instant now = Instant.now();
        // The status flip and its history rows are one unit: a withdrawn offer never shows without its
        // ACTIVE->WITHDRAWN entry, and a history row never exists for a row the update did not change.
        return tx.transactional(
            lifecycle
                .markWithdrawnMissing(tier, seenKeys, now)
                .flatMap(offerId ->
                    lifecycle
                        .appendStatusHistory(
                            offerId,
                            OfferStatus.ACTIVE,
                            OfferStatus.WITHDRAWN,
                            OfferLifecycleRepository.REASON_WITHDRAWN_MISSING,
                            now
                        )
                        .thenReturn(offerId)
                )
                .count()
                .doOnNext(withdrawn -> {
                    if (withdrawn != null && withdrawn > 0) {
                        run.withdrawn.put(tier, Math.toIntExact(withdrawn));
                    }
                })
                .then()
        );
    }

    private Mono<Long> findOfferId(SourceTier tier, String offerKey) {
        return db
            .sql("SELECT id FROM offer WHERE source_tier = :tier AND offer_key = :key")
            .bind("tier", tier.name())
            .bind("key", offerKey)
            .map((row, metadata) -> row.get(0, Long.class))
            .one();
    }

    private Mono<ReferenceKeyIndex> loadKeyIndex() {
        // The index comes from the loader, never from an ad-hoc read: a missing file must be loud, and the
        // classpath copy is what makes a packaged application resolve it at all.
        return Mono.fromCallable(() -> ReferenceKeyIndex.load(referenceDirectory)).subscribeOn(Schedulers.boundedElastic());
    }

    private static boolean hasWindow(OfferDraft draft) {
        return (
            draft.validFrom() != null ||
            draft.validTo() != null ||
            (draft.daysOfWeek() != null && !draft.daysOfWeek().isEmpty()) ||
            draft.startTime() != null ||
            draft.endTime() != null
        );
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    record Resolved(List<Long> cardProductIds, Long programmeId, List<String> reasons, List<WarningCode> warnings) {}

    /** Mutable tally for one run; the pipeline is sequential, so no synchronisation is needed. */
    private static final class Run {

        private int rowsRead;
        private int created;
        private int updated;
        private final Set<String> seen = new LinkedHashSet<>();
        private final Map<SourceTier, Set<String>> acceptedByTier = new EnumMap<>(SourceTier.class);
        private final Map<SourceTier, Set<String>> presentByTier = new EnumMap<>(SourceTier.class);
        private final Map<SourceTier, Integer> withdrawn = new EnumMap<>(SourceTier.class);
        private final List<RowRejection> rejections = new ArrayList<>();
        private final Map<WarningCode, Integer> warnings = new EnumMap<>(WarningCode.class);

        void accept(OfferDraft draft) {
            seen.add(draft.sourceTier() + "|" + draft.offerKey());
            acceptedByTier.computeIfAbsent(draft.sourceTier(), tier -> new LinkedHashSet<>()).add(draft.offerKey());
            present(draft.sourceTier(), draft.offerKey());
        }

        /**
         * A rejected row is present in the run: it must keep its key out of the withdrawal pass. A row whose tier
         * token did not parse is recorded as present in no tier - there is nothing to scope it to, and guessing one
         * would let a bad cell decide which tier gets withdrawn from.
         */
        void present(SourceTier tier, String key) {
            if (tier == null || isBlank(key)) {
                return;
            }
            presentByTier.computeIfAbsent(tier, t -> new LinkedHashSet<>()).add(key);
        }

        /** Every key this run saw for the tier, accepted or rejected; the set the withdrawal pass protects. */
        Set<String> presentIn(SourceTier tier) {
            return presentByTier.getOrDefault(tier, Set.of());
        }

        void reject(int rowNumber, String key, List<String> reasons) {
            rejections.add(new RowRejection(rowNumber, key, List.copyOf(reasons)));
        }

        void warn(OfferDraft draft, Resolved resolved, List<WarningCode> adapterWarnings) {
            for (WarningCode code : adapterWarnings) {
                warnings.merge(code, 1, Integer::sum);
            }
            for (WarningCode code : resolved.warnings()) {
                warnings.merge(code, 1, Integer::sum);
            }
            if (isBlank(draft.titleAr())) {
                warnings.merge(WarningCode.MISSING_ARABIC, 1, Integer::sum);
            }
            boolean keylessCard =
                draft.eligibilityKind() == EligibilityKind.CARD && (draft.cardKeys() == null || draft.cardKeys().isEmpty());
            if (keylessCard) {
                warnings.merge(WarningCode.CARD_WITHOUT_CARD_KEYS, 1, Integer::sum);
            }
        }

        ImportReport report() {
            return new ImportReport(rowsRead, created, updated, withdrawn, rejections.size(), rejections, warnings);
        }
    }
}
