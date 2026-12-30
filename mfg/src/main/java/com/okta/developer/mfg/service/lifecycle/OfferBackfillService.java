package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.config.MfgFeatureProperties;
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

    public OfferBackfillService(
        OfferBackfillRepository repository,
        OfferTaxonomyService taxonomy,
        OfferMatchTermService matchTerms,
        MfgFeatureProperties features
    ) {
        this.repository = repository;
        this.taxonomy = taxonomy;
        this.matchTerms = matchTerms;
        this.features = features;
    }

    /** One backfill report: offers visited and successful updates per derivation. */
    public record BackfillReport(int offersScanned, int dedupeUpdated, int taxonomyUpdated, int matchTermsUpdated) {}

    public Mono<BackfillReport> recomputeAll() {
        return recomputeAll(BATCH_SIZE);
    }

    public Mono<BackfillReport> recomputeAll(int batchSize) {
        int size = batchSize > 0 ? batchSize : BATCH_SIZE;
        return runBatch(0L, size, new Totals(0, 0, 0, 0)).map(totals ->
            new BackfillReport(totals.scanned(), totals.dedupe(), totals.taxonomy(), totals.match())
        );
    }

    private Mono<Totals> runBatch(long afterId, int batchSize, Totals totals) {
        return repository
            .findNextBatch(
                afterId,
                batchSize,
                features.taxonomyEnabled(),
                features.nearbyBusinessMatchingEnabled(),
                OfferTaxonomyClassifier.VERSION
            )
            .collectList()
            .flatMap(batch -> {
                if (batch.isEmpty()) {
                    return Mono.just(totals);
                }
                long lastId = batch.get(batch.size() - 1).id();
                return Flux.fromIterable(batch)
                    .concatMap(this::recomputeOffer)
                    .reduce(totals, Totals::plus)
                    .flatMap(next -> runBatch(lastId, batchSize, next));
            });
    }

    private Mono<Totals> recomputeOffer(BackfillOffer offer) {
        // Fill a missing dedupe key only; an existing non-null key was written at import from inputs the stored
        // children cannot fully reconstruct (brand key, programme key, eligibility texts) and must never be overwritten.
        Mono<Integer> dedupeStep =
            offer.dedupeKeyV2() != null
                ? Mono.just(0)
                : repository.updateDedupeKeyV2(offer.id(), OfferDedupeKeyV2.compute(dedupeInputs(offer))).thenReturn(1);

        boolean taxonomyStale = !Objects.equals(offer.taxonomyVersion(), OfferTaxonomyClassifier.VERSION);
        Mono<Integer> taxonomyStep =
            features.taxonomyEnabled() && taxonomyStale
                ? taxonomy.recompute(offer.id(), taxonomyInput(offer), DERIVED_BY_BACKFILL).thenReturn(1)
                : Mono.just(0);

        Mono<Integer> matchStep = features.nearbyBusinessMatchingEnabled()
            ? matchTerms.refresh(offer.id(), offer.merchantId(), matchInput(offer)).thenReturn(1)
            : Mono.just(0);

        return dedupeStep.flatMap(dedupe -> taxonomyStep.flatMap(tax -> matchStep.map(match -> new Totals(1, dedupe, tax, match))));
    }

    private static OfferDedupeKeyV2.Inputs dedupeInputs(BackfillOffer offer) {
        return new OfferDedupeKeyV2.Inputs(
            offer.merchantSlug(),
            offer.merchantNameEn(),
            null,
            offer.channel(),
            offer.marketScope(),
            offer.countryCode(),
            offer.cityKey(),
            offer.titleEn(),
            offer.titleAr(),
            offer.benefitType(),
            offer.benefitValue(),
            offer.promoCode(),
            offer.validFrom(),
            offer.validTo(),
            offer.daysOfWeek(),
            offer.startTime(),
            offer.endTime(),
            offer.eligibilityKind(),
            offer.cardFingerprint(),
            null,
            null,
            null
        );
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
