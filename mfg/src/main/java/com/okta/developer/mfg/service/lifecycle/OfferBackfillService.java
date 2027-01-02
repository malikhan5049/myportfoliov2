package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.BackfillOffer;
import com.okta.developer.mfg.repository.OfferBackfillRepository;
import com.okta.developer.mfg.service.importer.OfferDedupeKeyV2;
import com.okta.developer.mfg.service.matching.MatchDerivationInput;
import com.okta.developer.mfg.service.matching.OfferMatchTermService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyClassifier;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.util.Objects;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Converging backfill for stored offer derivations. Scans offers in ascending id batches, fills
 * {@code dedupe_key_v2} only when the stored column is null (an existing key created at import is never overwritten),
 * recomputes taxonomy with {@code derived_by = "BACKFILL"} when the taxonomy flag is on and the stored version is
 * stale or null, and re-derives match terms when nearby matching is on. With a flag off that derivation is skipped
 * and the selection predicate omits its stale clause, so a repeated run scans zero rows.
 */
@Service
public class OfferBackfillService {

    public static final int BATCH_SIZE = 500;
    private static final String DERIVED_BY_BACKFILL = "BACKFILL";

    private final OfferBackfillRepository repository;
    private final OfferTaxonomyService taxonomy;
    private final OfferMatchTermService matchTerms;
    private final MfgFeatureProperties features;
    private final OfferLifecycleProperties properties;

    public OfferBackfillService(
        OfferBackfillRepository repository,
        OfferTaxonomyService taxonomy,
        OfferMatchTermService matchTerms,
        MfgFeatureProperties features,
        OfferLifecycleProperties properties
    ) {
        this.repository = repository;
        this.taxonomy = taxonomy;
        this.matchTerms = matchTerms;
        this.features = features;
        this.properties = properties;
    }

    /** One backfill report: offers visited and successful updates per derivation. */
    public record BackfillReport(int offersScanned, int dedupeUpdated, int taxonomyUpdated, int matchTermsUpdated) {}

    /**
     * Runs the converging backfill bounded by the configured maximum batch count and wall-clock deadline. When
     * either limit is reached the recursion stops and the partial totals visited so far are returned.
     */
    public Mono<BackfillReport> recomputeAll() {
        return recomputeAll(BATCH_SIZE);
    }

    public Mono<BackfillReport> recomputeAll(int batchSize) {
        int size = batchSize > 0 ? batchSize : BATCH_SIZE;
        Budget budget = new Budget(System.nanoTime(), 0);
        return runBatch(0L, size, new Totals(0, 0, 0, 0), budget).map(totals ->
            new BackfillReport(totals.scanned(), totals.dedupe(), totals.taxonomy(), totals.match())
        );
    }

    private Mono<Totals> runBatch(long afterId, int batchSize, Totals totals, Budget budget) {
        if (budget.exhausted(properties)) {
            return Mono.just(totals);
        }
        return repository
            .findNextBatch(
                afterId,
                batchSize,
                features.taxonomyEnabled(),
                features.nearbyBusinessMatchingEnabled(),
                OfferTaxonomyClassifier.VERSION,
                OfferMatchTermService.DERIVATION_VERSION
            )
            .collectList()
            .flatMap(batch -> {
                if (batch.isEmpty()) {
                    return Mono.just(totals);
                }
                long lastId = batch.get(batch.size() - 1).id();
                Budget nextBudget = budget.afterBatch();
                return Flux.fromIterable(batch)
                    .concatMap(this::recomputeOffer)
                    .reduce(totals, Totals::plus)
                    .flatMap(next -> runBatch(lastId, batchSize, next, nextBudget));
            });
    }

    /** Elapsed-time and batch-count budget for one {@link #recomputeAll} run. */
    private record Budget(long startNanos, int batchesCompleted) {
        Budget afterBatch() {
            return new Budget(startNanos, batchesCompleted + 1);
        }

        boolean exhausted(OfferLifecycleProperties properties) {
            if (batchesCompleted >= properties.backfillMaxBatches()) {
                return true;
            }
            return System.nanoTime() - startNanos >= properties.backfillTimeout().toNanos();
        }
    }

    private Mono<Totals> recomputeOffer(BackfillOffer offer) {
        // Fill a missing dedupe key only; an existing non-null key was written at import and must never be
        // overwritten. Stored children cannot reconstruct the brand key, programme key or eligibility texts the
        // import key covers, so a legacy row receives a conservative per-row fallback key instead of a partial
        // semantic key that could falsely collide with an imported offer. The conditional update keeps a key a
        // concurrent import wrote between selection and update.
        Mono<Integer> dedupeStep =
            offer.dedupeKeyV2() != null
                ? Mono.just(0)
                : repository
                      .updateDedupeKeyV2(offer.id(), OfferDedupeKeyV2.fallbackKey(offer.sourceId(), offer.offerKey()))
                      .map(updated -> updated == null ? 0 : updated.intValue());

        boolean taxonomyStale = !Objects.equals(offer.taxonomyVersion(), OfferTaxonomyClassifier.VERSION);
        Mono<Integer> taxonomyStep =
            features.taxonomyEnabled() && taxonomyStale
                ? taxonomy.recompute(offer.id(), taxonomyInput(offer), DERIVED_BY_BACKFILL).thenReturn(1)
                : Mono.just(0);

        boolean matchStale = offer.matchDerivedVersion() == null || offer.matchDerivedVersion() < OfferMatchTermService.DERIVATION_VERSION;
        Mono<Integer> matchStep =
            features.nearbyBusinessMatchingEnabled() && matchStale
                ? matchTerms.refresh(offer.id(), offer.merchantId(), matchInput(offer)).thenReturn(1)
                : Mono.just(0);

        return dedupeStep.flatMap(dedupe -> taxonomyStep.flatMap(tax -> matchStep.map(match -> new Totals(1, dedupe, tax, match))));
    }

    private static OfferTaxonomyClassifier.TaxonomyInput taxonomyInput(BackfillOffer offer) {
        String categoryText = String.join(
            " ",
            nullToEmpty(offer.titleEn()),
            nullToEmpty(offer.titleAr()),
            nullToEmpty(offer.summaryEn()),
            nullToEmpty(offer.summaryAr())
        );
        return new OfferTaxonomyClassifier.TaxonomyInput(
            offer.category(),
            offer.channel(),
            offer.titleEn(),
            offer.titleAr(),
            offer.summaryEn(),
            offer.summaryAr(),
            offer.eligibilityKind(),
            offer.hasCardProduct(),
            offer.hasProgramme(),
            offer.promoCode(),
            offer.benefitType(),
            null,
            categoryText
        );
    }

    private static MatchDerivationInput matchInput(BackfillOffer offer) {
        return new MatchDerivationInput(
            offer.id(),
            offer.merchantId(),
            offer.category(),
            offer.channel(),
            offer.titleEn(),
            offer.titleAr(),
            offer.summaryEn(),
            offer.summaryAr(),
            offer.promoCode(),
            offer.benefitType(),
            offer.merchantSlug(),
            offer.merchantNameEn(),
            offer.merchantNameAr(),
            offer.merchantWebsite(),
            offer.countryCode(),
            offer.cityKey()
        );
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record Totals(int scanned, int dedupe, int taxonomy, int match) {
        Totals plus(Totals other) {
            return new Totals(scanned + other.scanned, dedupe + other.dedupe, taxonomy + other.taxonomy, match + other.match);
        }
    }
}
