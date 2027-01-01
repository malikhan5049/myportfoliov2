package com.okta.developer.mfg.service.taxonomy;

import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.OfferTaxonomyView;
import com.okta.developer.mfg.repository.TaxonomyAssignment;
import com.okta.developer.mfg.repository.TaxonomyRepository;
import com.okta.developer.mfg.repository.TaxonomyTerm;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Coordinates taxonomy classification, persistence and read models for offers. {@link #recompute} classifies the input
 * with the v1 classifier and replaces the offer's stored taxonomy rows and version in one write; {@link #clear}
 * removes rows and leaves {@code offer.taxonomy_version} null (used when the taxonomy feature flag is off).
 */
@Service
public class OfferTaxonomyService {

    private static final Duration ACTIVE_TERMS_CACHE_TTL = Duration.ofSeconds(60);
    private static final Duration FACETS_CACHE_TTL = Duration.ofSeconds(60);
    private static final int MAX_IN_FLIGHT_FACETS = 500;

    private final TaxonomyRepository repository;
    private final OfferTaxonomyClassifier classifier;
    private final OfferCandidateRepository candidates;
    private final Clock clock;
    private final Map<FacetCacheKey, CachedFacets> facetsCache = new ConcurrentHashMap<>();
    private final Map<FacetCacheKey, Mono<FacetCounts>> facetsInFlight = new ConcurrentHashMap<>();

    private volatile CachedTerms activeTermsCache;

    @Autowired
    public OfferTaxonomyService(TaxonomyRepository repository, OfferTaxonomyClassifier classifier, OfferCandidateRepository candidates) {
        this(repository, classifier, candidates, Clock.systemUTC());
    }

    OfferTaxonomyService(
        TaxonomyRepository repository,
        OfferTaxonomyClassifier classifier,
        OfferCandidateRepository candidates,
        Clock clock
    ) {
        this.repository = repository;
        this.classifier = classifier;
        this.candidates = candidates;
        this.clock = clock;
    }

    /**
     * Active catalogue terms ordered {@code dimension, sort_order, code}. The list is cached for 60 seconds so repeated
     * metadata reads do not re-query the catalogue.
     */
    public Mono<List<TaxonomyTerm>> activeTerms() {
        Instant now = clock.instant();
        CachedTerms cached = activeTermsCache;
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return Mono.just(cached.terms());
        }
        return repository
            .findActiveTerms()
            .collectList()
            .map(terms -> {
                List<TaxonomyTerm> copy = List.copyOf(terms);
                activeTermsCache = new CachedTerms(copy, now.plus(ACTIVE_TERMS_CACHE_TTL));
                return copy;
            });
    }

    private record CachedTerms(List<TaxonomyTerm> terms, Instant expiresAt) {}

    /** Classifies {@code input} with {@code derivedBy} and replaces the offer's taxonomy rows at v1. */
    public Mono<Void> recompute(Long offerId, OfferTaxonomyClassifier.TaxonomyInput input, String derivedBy) {
        List<TaxonomyAssignment> assignments = classifier.classify(input, derivedBy);
        return repository.replaceOfferTerms(offerId, assignments, OfferTaxonomyClassifier.VERSION);
    }

    public Mono<Void> clear(Long offerId) {
        return repository.clearOfferTerms(offerId);
    }

    public Mono<OfferTaxonomyView> view(Long offerId) {
        return repository.findOfferTaxonomy(offerId);
    }

    public Mono<Map<Long, OfferTaxonomyView>> views(Collection<Long> offerIds) {
        return repository.findOfferTaxonomy(offerIds);
    }

    /** Expands every requested code to itself plus all of its active descendants. */
    public Mono<Set<String>> expandCodes(Set<String> codes) {
        return repository.expandWithDescendants(codes);
    }

    /**
     * Counts facets for {@code query}: the domain facet ignores the category selection while applying the offer-type
     * selection, and the offer-type facet ignores the offer-type selection while applying the category selection.
     * Every active term of the dimension is present in the result, zero-count entries included, in catalogue order.
     */
    public Mono<FacetCounts> facets(NearbyQuery query, int freshnessTtlDays) {
        FacetCacheKey key = new FacetCacheKey(query, freshnessTtlDays);
        Instant now = clock.instant();
        CachedFacets cached = facetsCache.get(key);
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return Mono.just(cached.counts());
        }
        return Mono.defer(() -> {
            Instant check = clock.instant();
            CachedFacets again = facetsCache.get(key);
            if (again != null && check.isBefore(again.expiresAt())) {
                return Mono.just(again.counts());
            }
            if (facetsInFlight.size() > MAX_IN_FLIGHT_FACETS) {
                facetsInFlight.clear();
            }
            return facetsInFlight.computeIfAbsent(key, k -> loadFacets(k, query, freshnessTtlDays));
        });
    }

    private Mono<FacetCounts> loadFacets(FacetCacheKey key, NearbyQuery query, int freshnessTtlDays) {
        return candidates
            .computeFacets(query, freshnessTtlDays, true, true)
            .flatMap(counts ->
                Mono.zip(
                    repository.fillZeroCounts(counts.domain(), "DOMAIN"),
                    repository.fillZeroCounts(counts.offerType(), "OFFER_TYPE")
                ).map(tuple -> new FacetCounts(tuple.getT1(), tuple.getT2()))
            )
            .doOnNext(counts -> facetsCache.put(key, new CachedFacets(counts, clock.instant().plus(FACETS_CACHE_TTL))))
            .doFinally(signal -> facetsInFlight.remove(key))
            .cache();
    }

    private record FacetCacheKey(NearbyQuery query, int freshnessTtlDays) {}

    private record CachedFacets(FacetCounts counts, Instant expiresAt) {}
}
