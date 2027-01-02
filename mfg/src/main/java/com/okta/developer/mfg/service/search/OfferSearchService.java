package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.config.OfferSearchProperties;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.repository.AppliedFilters;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.MatchAnchor;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.OfferMatchProfile;
import com.okta.developer.mfg.repository.OfferMatchRepository;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.repository.OfferTaxonomyView;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.matching.CityResolver;
import com.okta.developer.mfg.service.matching.MatchContext;
import com.okta.developer.mfg.service.matching.NearbyBusinessService;
import com.okta.developer.mfg.service.matching.OfferMatchOutcome;
import com.okta.developer.mfg.service.matching.OfferMatchService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyClassifier;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Runs one nearby search: resolves the market country and city scope from the centre, fetches every candidate from
 * the candidate repository, deduplicates, ranks, diversifies and pages one global stream, then partitions the page
 * into the {@code nearby}, {@code online} and {@code unmatched} groups.
 *
 * <p>With {@code mfg.features.nearby-business-matching.enabled=true} the flow evaluates every candidate with
 * {@link OfferMatchService} against the nearby businesses and explicit city resolutions: ineligible offers
 * (unsatisfied explicit branch or city restrictions) are dropped; anchored offers (including matched ONLINE offers)
 * enter {@code nearby}; unmatched ONLINE offers enter {@code online}; unmatched non-online offers enter
 * {@code unmatched}. The match outcome fills {@code match}, {@code anchorType}, {@code distanceMetres} and the
 * anchor coordinates, while the offer profile supplies {@code brandKey}.
 *
 * <p>With the matching flag off the legacy two-group behaviour is kept: branch-nearby and city-scoped non-online
 * offers form {@code nearby}, ONLINE offers form {@code online}, {@code unmatched} stays empty and every row keeps
 * {@code match=null} and {@code anchorType="NONE"}.
 *
 * <p>The repository is asked for a bounded candidate window so ranking and pagination stay cheap: the first page
 * fetches {@link #CANDIDATE_WINDOW} rows and deeper pages grow the window with the offset up to
 * {@link #MAX_CANDIDATES} rows. The response {@code total} is not the window size: it is the true, uncapped count of
 * deduplicated eligible offers for the same radius, coordinates and filters, computed in SQL by
 * {@link OfferCandidateRepository} independently of limit, offset and the candidate window. {@code hasMore} is
 * therefore only true when the next offset can still serve a row from the window or a grown window, so a load-more
 * client never loops on empty pages when the true total exceeds what the candidate window can serve. When the
 * taxonomy feature flag is on, the page offers are enriched with their stored taxonomy views and the response carries
 * facet counts over all active terms plus {@code taxonomyVersion = 1}; with the flag off those fields stay empty and
 * {@code taxonomyVersion = 0}.
 */
@Service
public class OfferSearchService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferSearchService.class);

    private static final double EARTH_RADIUS_METRES = 6_371_000d;
    private static final int DEFAULT_SOURCE_PRIORITY = 100;
    private static final int MAX_CANDIDATES = 2_000;
    private static final int CANDIDATE_WINDOW = 500;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 200;
    private static final int MIN_OFFSET = 0;
    private static final int MAX_OFFSET = 2_000;
    private static final int TAXONOMY_VERSION_OFF = 0;
    private static final String ANCHOR_TYPE_NONE = "NONE";
    private static final Duration SEARCH_BUILD_TIMEOUT = Duration.ofSeconds(3);

    /** Lower source priority wins; ties break on freshness, closeness and id. Used to pick legacy dedupe winners. */
    private static final Comparator<OfferSummary> RANK_ORDER = Comparator
        .comparingInt((OfferSummary offer) -> offer.sourcePriority() == null ? DEFAULT_SOURCE_PRIORITY : offer.sourcePriority())
        .thenComparing(OfferSummary::lastVerifiedAt, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(OfferSummary::distanceMetres, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(OfferSummary::id, Comparator.nullsLast(Comparator.naturalOrder()));

    /** Matching-flow dedupe winner order: source priority, then source id, then offer id. */
    private static final Comparator<OfferSummary> MATCH_DEDUPE_ORDER = Comparator
        .comparingInt((OfferSummary offer) -> offer.sourcePriority() == null ? DEFAULT_SOURCE_PRIORITY : offer.sourcePriority())
        .thenComparing(OfferSummary::sourceId, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(OfferSummary::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private final OfferCandidateRepository candidates;
    private final OfferLifecycleProperties properties;
    private final CityRegistry cityRegistry;
    private final OfferMarketPolicy marketPolicy;
    private final OfferRankingService ranking;
    private final MfgFeatureProperties features;
    private final OfferTaxonomyService taxonomy;
    private final NearbyBusinessService nearbyBusiness;
    private final OfferMatchService matchService;
    private final OfferMatchRepository matchProfiles;
    private final CityResolver cityResolver;
    private final OfferSearchMetrics metrics;
    private final OfferSearchProperties searchProperties;
    private final Semaphore bulkhead;

    public OfferSearchService(
        OfferCandidateRepository candidates,
        OfferLifecycleProperties properties,
        OfferSearchProperties searchProperties,
        CityRegistry cityRegistry,
        OfferMarketPolicy marketPolicy,
        OfferRankingService ranking,
        MfgFeatureProperties features,
        OfferTaxonomyService taxonomy,
        NearbyBusinessService nearbyBusiness,
        OfferMatchService matchService,
        OfferMatchRepository matchProfiles,
        CityResolver cityResolver,
        OfferSearchMetrics metrics
    ) {
        this.candidates = candidates;
        this.properties = properties;
        this.searchProperties = searchProperties;
        this.bulkhead = new Semaphore(Math.max(1, searchProperties.maxConcurrent()));
        this.cityRegistry = cityRegistry;
        this.marketPolicy = marketPolicy;
        this.ranking = ranking;
        this.features = features;
        this.taxonomy = taxonomy;
        this.nearbyBusiness = nearbyBusiness;
        this.matchService = matchService;
        this.matchProfiles = matchProfiles;
        this.cityResolver = cityResolver;
        this.metrics = metrics;
    }

    public Mono<NearbySearchResponse> search(NearbyQuery query) {
        OfferMarketPolicy.MarketResolution resolution =
            marketPolicy.resolve(query.latitude(), query.longitude(), query.countryCode());
        String country = resolution.resolvedCountry() == null ? "" : resolution.resolvedCountry();
        Set<String> cityKeys = cityKeysWithin(query);
        int limit = clamp(query.limit(), MIN_LIMIT, MAX_LIMIT);
        int offset = clamp(query.offset(), MIN_OFFSET, MAX_OFFSET);
        NearbyQuery effective = new NearbyQuery(
            query.latitude(),
            query.longitude(),
            query.radiusMetres(),
            query.eligibilityKind(),
            query.cardProductId(),
            limit,
            query.categories(),
            query.q(),
            query.cardProductIds(),
            country,
            cityKeys,
            offset,
            query.categoryCodes(),
            query.offerTypeCodes(),
            query.merchantIds(),
            query.brandKeys(),
            query.issuers(),
            query.appliedCategoryCodes(),
            query.appliedOfferTypeCodes()
        );
        int ttl = properties.freshnessTtlDays();
        boolean taxonomyEnabled = features.taxonomyEnabled();
        boolean matchingEnabled = features.nearbyBusinessMatchingEnabled();
        int maxCandidates = candidateCap(limit, offset);
        String context = "limit=" + limit + " offset=" + offset + " country=" + country;
        Duration deadline = searchProperties.timeout();
        return Mono.defer(() -> {
            if (!bulkhead.tryAcquire()) {
                metrics.recordRejected("busy");
                return Mono.error(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "search_busy"));
            }
            long startedAt = System.nanoTime();
            Mono<Void> freshnessExcluded = freshnessExcluded(ttl);
            Mono<List<OfferSummary>> loaded = Mono.defer(() -> {
                long phaseStart = System.nanoTime();
                Mono<List<OfferSummary>> fetch = matchingEnabled
                    ? candidates.findMatchingCandidates(effective, ttl, maxCandidates).collectList()
                    : candidates.findCandidates(effective, ttl, maxCandidates).collectList();
                return fetch.doOnNext(rows ->
                    recordPhase("candidate_fetch", elapsedSince(phaseStart), context + " candidates=" + rows.size())
                );
            });
            Mono<SearchCount> counted = Mono.defer(() ->
                matchingEnabled
                    ? countMatching(effective, ttl)
                    : candidates.countLegacyEligibleCandidates(effective, ttl).map(total -> new SearchCount(total, Map.of()))
            );
            return freshnessExcluded
                .then(Mono.zip(loaded, counted))
                .flatMap(tuple -> {
                    List<OfferSummary> rows = tuple.getT1();
                    SearchCount searchCount = tuple.getT2();
                    long phaseStart = System.nanoTime();
                    return Mono
                        .defer(() -> {
                            if (matchingEnabled) {
                                return buildMatchingResponse(
                                    effective,
                                    rows,
                                    resolution,
                                    limit,
                                    offset,
                                    ttl,
                                    taxonomyEnabled,
                                    maxCandidates,
                                    searchCount
                                );
                            }
                            return buildLegacyResponse(
                                effective,
                                rows,
                                resolution,
                                limit,
                                offset,
                                ttl,
                                taxonomyEnabled,
                                maxCandidates,
                                searchCount.total()
                            );
                        })
                        .subscribeOn(Schedulers.boundedElastic())
                        .timeout(SEARCH_BUILD_TIMEOUT)
                        .doOnNext(response ->
                            recordPhase("build_response", elapsedSince(phaseStart), context + " candidates=" + rows.size())
                        );
                })
                .timeout(deadline)
                .doFinally(signal -> bulkhead.release())
                .onErrorMap(TimeoutException.class, error -> {
                    metrics.recordTimeout();
                    return new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "search_timeout");
                })
                .doOnSuccess(response -> recordPhase("total", elapsedSince(startedAt), context));
        });
    }

    /**
     * Resolves the matching-flow city eligibility for every distinct non-blank city key among the candidate rows (not
     * just the fetched window) and counts distinct serving dedupe keys among eligible offers in SQL.
     */
    private Mono<SearchCount> countMatching(NearbyQuery effective, int ttl) {
        return candidates
            .findMatchingCityKeys(effective, ttl)
            .collectList()
            .flatMap(keys -> resolveCities(new LinkedHashSet<>(keys), effective.latitude(), effective.longitude()))
            .flatMap(resolutions -> {
                List<String> eligibleCityKeys = resolutions
                    .entrySet()
                    .stream()
                    .filter(entry -> entry.getValue() != null && entry.getValue().insideCity())
                    .map(Map.Entry::getKey)
                    .sorted()
                    .toList();
                return candidates
                    .countMatchingEligibleCandidates(effective, ttl, eligibleCityKeys)
                    .map(total -> new SearchCount(total, resolutions));
            });
    }

    private void recordPhase(String phase, Duration duration, String context) {
        metrics.recordPhase(phase, duration);
        Duration slowThreshold = searchProperties.slowThreshold();
        if (slowThreshold != null && duration.compareTo(slowThreshold) > 0) {
            LOG.warn(
                "Offer search phase '{}' took {}ms (slow threshold {}ms, {})",
                phase,
                duration.toMillis(),
                slowThreshold.toMillis(),
                context
            );
        }
    }

    private static Duration elapsedSince(long startNanos) {
        return Duration.ofNanos(Math.max(0L, System.nanoTime() - startNanos));
    }

    private Mono<Void> freshnessExcluded(int ttl) {
        return candidates
            .countFreshnessExcludedBySource(ttl)
            .doOnNext(this::recordFreshnessExcluded)
            .onErrorResume(error -> Mono.empty())
            .then();
    }

    private void recordFreshnessExcluded(Map<String, Long> counts) {
        if (counts == null || counts.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Long> entry : counts.entrySet()) {
            if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null && entry.getValue() > 0) {
                metrics.recordFreshnessExcluded(entry.getKey());
            }
        }
    }

    private Mono<NearbySearchResponse> buildLegacyResponse(
        NearbyQuery effective,
        List<OfferSummary> rows,
        OfferMarketPolicy.MarketResolution resolution,
        int limit,
        int offset,
        int ttl,
        boolean taxonomyEnabled,
        int maxCandidates,
        long total
    ) {
        List<OfferSummary> deduped = dedupeByRank(rows);
        List<OfferSummary> eligible = new ArrayList<>(deduped.size());
        for (OfferSummary row : deduped) {
            if (row.channel() == OfferChannel.ONLINE) {
                eligible.add(row);
            } else if (row.branchId() != null) {
                eligible.add(row);
            } else if (row.cityKey() != null && effective.cityKeys().contains(row.cityKey())) {
                eligible.add(withCityScope(row, effective));
            }
        }
        List<OfferSummary> ranked = ranking.rank(eligible, effective.q());
        List<OfferSummary> diversified = ranking.diversify(ranked, limit);
        List<OfferSummary> page = ranking.page(diversified, offset, limit);
        int servable = eligible.size();
        int trueTotal = totalAsInt(total);
        return Mono.zip(enrichPage(page, taxonomyEnabled), facets(effective, ttl, taxonomyEnabled)).map(tuple -> {
            List<OfferSummary> enriched = tuple.getT1();
            List<OfferSummary> nearby = new ArrayList<>();
            List<OfferSummary> online = new ArrayList<>();
            for (OfferSummary offer : enriched) {
                if (offer.channel() == OfferChannel.ONLINE) {
                    online.add(offer);
                } else {
                    nearby.add(offer);
                }
            }
            metrics.recordServable(total);
            metrics.recordSourceDistribution(enriched);
            return response(
                effective,
                resolution,
                nearby,
                online,
                List.of(),
                trueTotal,
                servable,
                maxCandidates,
                enriched.size(),
                offset,
                taxonomyEnabled,
                tuple.getT2()
            );
        });
    }

    private Mono<NearbySearchResponse> buildMatchingResponse(
        NearbyQuery effective,
        List<OfferSummary> rows,
        OfferMarketPolicy.MarketResolution resolution,
        int limit,
        int offset,
        int ttl,
        boolean taxonomyEnabled,
        int maxCandidates,
        SearchCount searchCount
    ) {
        List<Long> candidateIds = rows
            .stream()
            .map(OfferSummary::id)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        Mono<Map<Long, OfferMatchProfile>> profiles = matchProfiles.findProfiles(candidateIds);
        Mono<List<BusinessPlace>> places = nearbyBusiness
            .findWithinLocalBranches(effective.latitude(), effective.longitude(), effective.radiusMetres())
            .onErrorResume(error -> Mono.just(List.of()));
        Map<String, CityResolver.CityResolution> cityResolutions = searchCount.cityResolutions();
        return Mono.zip(profiles, places).flatMap(tuple -> {
            Map<Long, OfferMatchProfile> profileById = tuple.getT1();
            MatchContext context = new MatchContext(
                effective.latitude(),
                effective.longitude(),
                effective.radiusMetres(),
                resolution.resolvedCountry(),
                tuple.getT2(),
                cityResolutions
            );
            List<OfferSummary> eligible = new ArrayList<>();
            for (OfferSummary row : rows) {
                OfferMatchProfile profile = profileById.get(row.id());
                if (profile == null) {
                    profile = new OfferMatchProfile(row.id(), null, null, null, List.of());
                }
                OfferMatchOutcome outcome = matchService.evaluate(row, profile, context);
                if (outcome == null || !outcome.eligible()) {
                    continue;
                }
                eligible.add(withMatch(row, profile, outcome));
            }
            return finishMatchingResponse(
                effective,
                eligible,
                resolution,
                limit,
                offset,
                ttl,
                taxonomyEnabled,
                maxCandidates,
                searchCount.total()
            );
        });
    }

    private Mono<NearbySearchResponse> finishMatchingResponse(
        NearbyQuery effective,
        List<OfferSummary> eligible,
        OfferMarketPolicy.MarketResolution resolution,
        int limit,
        int offset,
        int ttl,
        boolean taxonomyEnabled,
        int maxCandidates,
        long total
    ) {
        List<OfferSummary> deduped = dedupeByMatchRank(eligible);
        List<OfferSummary> ranked = ranking.rank(deduped, effective.q());
        List<OfferSummary> diversified = ranking.diversify(ranked, limit);
        List<OfferSummary> page = ranking.page(diversified, offset, limit);
        int servable = deduped.size();
        int trueTotal = totalAsInt(total);
        return Mono.zip(enrichPage(page, taxonomyEnabled), facets(effective, ttl, taxonomyEnabled)).map(tuple -> {
            List<OfferSummary> enriched = tuple.getT1();
            List<OfferSummary> nearby = new ArrayList<>();
            List<OfferSummary> online = new ArrayList<>();
            List<OfferSummary> unmatched = new ArrayList<>();
            for (OfferSummary offer : enriched) {
                boolean anchored = offer.match() != null && offer.match().anchor() != null;
                if (anchored) {
                    nearby.add(offer);
                } else if (offer.channel() == OfferChannel.ONLINE) {
                    online.add(offer);
                } else {
                    unmatched.add(offer);
                }
            }
            metrics.recordServable(total);
            metrics.recordSourceDistribution(enriched);
            for (OfferSummary offer : enriched) {
                boolean anchored = offer.match() != null && offer.match().anchor() != null;
                if (offer.match() != null) {
                    metrics.recordMatch(offer.match().method());
                }
                if (!anchored) {
                    metrics.recordUnmatched(offer.channel() == null ? null : offer.channel().name());
                }
            }
            return response(
                effective,
                resolution,
                nearby,
                online,
                unmatched,
                trueTotal,
                servable,
                maxCandidates,
                enriched.size(),
                offset,
                taxonomyEnabled,
                tuple.getT2()
            );
        });
    }

    private Mono<Map<String, CityResolver.CityResolution>> resolveCities(Set<String> cityKeys, double latitude, double longitude) {
        if (cityKeys == null || cityKeys.isEmpty()) {
            return Mono.just(Map.of());
        }
        return Flux
            .fromIterable(cityKeys)
            .concatMap(key -> cityResolver.resolve(key, latitude, longitude))
            .filter(Objects::nonNull)
            .collectMap(CityResolver.CityResolution::cityKey, resolution -> resolution);
    }

    private Mono<List<OfferSummary>> enrichPage(List<OfferSummary> page, boolean taxonomyEnabled) {
        if (!taxonomyEnabled || page.isEmpty()) {
            return Mono.just(page);
        }
        List<Long> pageIds = page.stream().map(OfferSummary::id).toList();
        return taxonomy
            .views(pageIds)
            .map(views ->
                page
                    .stream()
                    .map(offer -> withTaxonomy(offer, views.getOrDefault(offer.id(), OfferTaxonomyView.empty())))
                    .toList()
            );
    }

    private Mono<FacetCounts> facets(NearbyQuery effective, int ttl, boolean taxonomyEnabled) {
        return taxonomyEnabled
            ? taxonomy.facets(effective, ttl)
            : Mono.just(new FacetCounts(List.of(), List.of()));
    }

    private NearbySearchResponse response(
        NearbyQuery effective,
        OfferMarketPolicy.MarketResolution resolution,
        List<OfferSummary> nearby,
        List<OfferSummary> online,
        List<OfferSummary> unmatched,
        int total,
        int servable,
        int maxCandidates,
        int returned,
        int offset,
        boolean taxonomyEnabled,
        FacetCounts facetCounts
    ) {
        int taxonomyVersion = taxonomyEnabled ? OfferTaxonomyClassifier.VERSION : TAXONOMY_VERSION_OFF;
        int nextOffset = offset + returned;
        boolean moreServableInWindow = nextOffset < servable;
        boolean windowCanGrow = candidateCap(effective.limit(), nextOffset) > maxCandidates;
        boolean hasMore = returned > 0 && nextOffset < total && (moreServableInWindow || windowCanGrow);
        AppliedFilters applied = new AppliedFilters(
            List.copyOf(effective.appliedCategoryCodes()),
            List.copyOf(effective.appliedOfferTypeCodes()),
            List.copyOf(effective.merchantIds()),
            List.copyOf(effective.issuers())
        );
        return new NearbySearchResponse(
            List.copyOf(nearby),
            List.copyOf(online),
            List.copyOf(unmatched),
            effective.latitude(),
            effective.longitude(),
            effective.radiusMetres(),
            total,
            returned,
            hasMore,
            nextOffset,
            resolution.marketResolved(),
            resolution.resolvedCountry(),
            taxonomyVersion,
            applied,
            facetCounts
        );
    }

    private static OfferSummary withMatch(OfferSummary row, OfferMatchProfile profile, OfferMatchOutcome outcome) {
        MatchAnchor anchor = outcome.match() == null ? null : outcome.match().anchor();
        Double anchorLatitude = anchor == null ? null : anchor.latitude();
        Double anchorLongitude = anchor == null ? null : anchor.longitude();
        String brandKey = profile == null ? row.brandKey() : profile.brandKey();
        String anchorType = outcome.anchorType() == null ? ANCHOR_TYPE_NONE : outcome.anchorType();
        return new OfferSummary(
            row.id(),
            row.offerKey(),
            row.titleEn(),
            row.titleAr(),
            row.summaryEn(),
            row.summaryAr(),
            row.category(),
            row.channel(),
            row.condition(),
            row.price(),
            row.originalPrice(),
            row.currency(),
            row.flyerUrl(),
            row.flyerPages(),
            row.merchantSlug(),
            row.merchantNameEn(),
            row.merchantNameAr(),
            row.branchId(),
            row.branchAddressEn(),
            row.branchCity(),
            outcome.distanceMetres(),
            row.sourceUrl(),
            row.lastVerifiedAt(),
            row.confidence(),
            row.deepLink(),
            row.eligibilityKind(),
            row.eligibilityTextEn(),
            row.eligibilityTextAr(),
            row.validFrom(),
            row.validTo(),
            anchorLatitude,
            anchorLongitude,
            row.promoCode(),
            row.benefitType(),
            row.benefitValue(),
            row.countryCode(),
            row.marketScope(),
            row.cityKey(),
            row.sourceName(),
            row.sourceLicense(),
            row.sourceAttributionUrl(),
            row.sourcePriority(),
            row.dedupeKey(),
            row.lastObservedAt(),
            row.sourceId(),
            row.categoryPaths(),
            row.categoryTerms(),
            row.offerTypes(),
            brandKey,
            outcome.match(),
            anchorType,
            row.affiliateProgram(),
            row.affiliateDisclosure()
        );
    }

    private static OfferSummary withTaxonomy(OfferSummary row, OfferTaxonomyView view) {
        return new OfferSummary(
            row.id(),
            row.offerKey(),
            row.titleEn(),
            row.titleAr(),
            row.summaryEn(),
            row.summaryAr(),
            row.category(),
            row.channel(),
            row.condition(),
            row.price(),
            row.originalPrice(),
            row.currency(),
            row.flyerUrl(),
            row.flyerPages(),
            row.merchantSlug(),
            row.merchantNameEn(),
            row.merchantNameAr(),
            row.branchId(),
            row.branchAddressEn(),
            row.branchCity(),
            row.distanceMetres(),
            row.sourceUrl(),
            row.lastVerifiedAt(),
            row.confidence(),
            row.deepLink(),
            row.eligibilityKind(),
            row.eligibilityTextEn(),
            row.eligibilityTextAr(),
            row.validFrom(),
            row.validTo(),
            row.branchLatitude(),
            row.branchLongitude(),
            row.promoCode(),
            row.benefitType(),
            row.benefitValue(),
            row.countryCode(),
            row.marketScope(),
            row.cityKey(),
            row.sourceName(),
            row.sourceLicense(),
            row.sourceAttributionUrl(),
            row.sourcePriority(),
            row.dedupeKey(),
            row.lastObservedAt(),
            row.sourceId(),
            view.categoryPaths(),
            view.categoryTerms(),
            view.offerTypes(),
            row.brandKey(),
            row.match(),
            row.anchorType(),
            row.affiliateProgram(),
            row.affiliateDisclosure()
        );
    }

    private Set<String> cityKeysWithin(NearbyQuery query) {
        Set<String> keys = new LinkedHashSet<>();
        for (CityRegistry.City city : cityRegistry.cities()) {
            if (
                haversineMetres(query.latitude(), query.longitude(), city.latitude(), city.longitude()) <=
                query.radiusMetres()
            ) {
                keys.add(city.key());
            }
        }
        return keys;
    }

    private OfferSummary withCityScope(OfferSummary row, NearbyQuery query) {
        CityRegistry.City city = row.cityKey() == null ? null : cityRegistry.byKey(row.cityKey()).orElse(null);
        if (city == null) {
            return row;
        }
        double distance = haversineMetres(query.latitude(), query.longitude(), city.latitude(), city.longitude());
        return new OfferSummary(
            row.id(),
            row.offerKey(),
            row.titleEn(),
            row.titleAr(),
            row.summaryEn(),
            row.summaryAr(),
            row.category(),
            row.channel(),
            row.condition(),
            row.price(),
            row.originalPrice(),
            row.currency(),
            row.flyerUrl(),
            row.flyerPages(),
            row.merchantSlug(),
            row.merchantNameEn(),
            row.merchantNameAr(),
            row.branchId(),
            row.branchAddressEn(),
            city.nameEn(),
            distance,
            row.sourceUrl(),
            row.lastVerifiedAt(),
            row.confidence(),
            row.deepLink(),
            row.eligibilityKind(),
            row.eligibilityTextEn(),
            row.eligibilityTextAr(),
            row.validFrom(),
            row.validTo(),
            row.branchLatitude(),
            row.branchLongitude(),
            row.promoCode(),
            row.benefitType(),
            row.benefitValue(),
            row.countryCode(),
            row.marketScope(),
            row.cityKey(),
            row.sourceName(),
            row.sourceLicense(),
            row.sourceAttributionUrl(),
            row.sourcePriority(),
            row.dedupeKey(),
            row.lastObservedAt(),
            row.sourceId(),
            row.categoryPaths(),
            row.categoryTerms(),
            row.offerTypes(),
            row.brandKey(),
            row.match(),
            row.anchorType(),
            row.affiliateProgram(),
            row.affiliateDisclosure()
        );
    }

    /**
     * Picks one winner per serving dedupe key for the legacy flow: the row that sorts first under
     * {@link #RANK_ORDER}.
     */
    static List<OfferSummary> dedupeByRank(List<OfferSummary> rows) {
        return dedupe(rows, RANK_ORDER);
    }

    /**
     * Picks one winner per serving dedupe key for the matching flow: source priority, then source id, then offer id.
     */
    private static List<OfferSummary> dedupeByMatchRank(List<OfferSummary> rows) {
        return dedupe(rows, MATCH_DEDUPE_ORDER);
    }

    private static List<OfferSummary> dedupe(List<OfferSummary> rows, Comparator<OfferSummary> winnerOrder) {
        Comparator<OfferSummary> preferAffiliate = Comparator
            .comparingInt((OfferSummary offer) ->
                offer.affiliateDisclosure() || (offer.affiliateProgram() != null && !offer.affiliateProgram().isBlank()) ? 0 : 1
            )
            .thenComparing(winnerOrder);
        List<OfferSummary> ranked = new ArrayList<>(rows);
        ranked.sort(winnerOrder);
        Map<String, OfferSummary> winners = new LinkedHashMap<>();
        for (OfferSummary row : ranked) {
            winners.merge(OfferRankingService.servingDedupeKey(row), row, (existing, candidate) ->
                preferAffiliate.compare(existing, candidate) <= 0 ? existing : candidate
            );
        }
        return new ArrayList<>(winners.values());
    }

    /**
     * Candidate window for a page: the default hotpath page fetches {@link #CANDIDATE_WINDOW} rows; deeper offsets
     * grow the window by the offset so pagination can reach beyond the first page without ever fetching more than
     * {@link #MAX_CANDIDATES} rows. The requested limit is always bounded by {@link #MAX_LIMIT}, which is smaller than
     * {@link #CANDIDATE_WINDOW}, so every page slice fits inside the grown window.
     */
    static int candidateCap(int limit, int offset) {
        long safeOffset = Math.max(offset, 0);
        long pageEnd = Math.max(limit, 0) + safeOffset;
        long grown = Math.max(safeOffset + CANDIDATE_WINDOW, pageEnd);
        return (int) Math.min(MAX_CANDIDATES, Math.max(CANDIDATE_WINDOW, grown));
    }

    private static int totalAsInt(long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double haversineMetres(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a =
            Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METRES * Math.asin(Math.min(1d, Math.sqrt(a)));
    }

    /** True uncapped total from the repository plus the city resolutions needed by matching evaluation. */
    private record SearchCount(long total, Map<String, CityResolver.CityResolution> cityResolutions) {}
}
