package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.repository.AppliedFilters;
import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.repository.OfferTaxonomyView;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyClassifier;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Runs one nearby search: resolves the market country and city scope from the centre, fetches every candidate from
 * the candidate repository, deduplicates, ranks, diversifies and pages one global stream, then partitions the page
 * into the {@code nearby} and {@code online} groups (the {@code unmatched} group stays empty until matching lands).
 *
 * <p>Online offers are market-gated by the candidate SQL: when the centre resolves to no country only GLOBAL or
 * unscoped online offers survive (GCC/COUNTRY offers stay excluded), and the response reports the unresolved market.
 * Non-online rows are purely proximity-driven - branch-resolved rows are included directly, and city-scoped rows
 * (no branch inside the radius) are included only when their registry city lies within the radius and take their
 * distance and city name from the registry centroid. Rows with neither a branch nor a qualifying city scope are not
 * eligible.
 *
 * <p>The repository is asked for up to {@link #MAX_CANDIDATES} rows so ranking and pagination run over the full
 * candidate stream rather than a pre-limited window. When the taxonomy feature flag is on, the page offers are
 * enriched with their stored taxonomy views and the response carries facet counts over all active terms plus
 * {@code taxonomyVersion = 1}; with the flag off those fields stay empty and {@code taxonomyVersion = 0}.
 */
@Service
public class OfferSearchService {

    private static final double EARTH_RADIUS_METRES = 6_371_000d;
    private static final int DEFAULT_SOURCE_PRIORITY = 100;
    private static final int MAX_CANDIDATES = 2_000;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 200;
    private static final int MIN_OFFSET = 0;
    private static final int MAX_OFFSET = 2_000;
    private static final int TAXONOMY_VERSION_OFF = 0;

    /** Lower source priority wins; ties break on freshness, closeness and id. Used to pick dedupe winners. */
    private static final Comparator<OfferSummary> RANK_ORDER = Comparator
        .comparingInt((OfferSummary offer) -> offer.sourcePriority() == null ? DEFAULT_SOURCE_PRIORITY : offer.sourcePriority())
        .thenComparing(OfferSummary::lastVerifiedAt, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(OfferSummary::distanceMetres, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(OfferSummary::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private final OfferCandidateRepository candidates;
    private final OfferLifecycleProperties properties;
    private final CityRegistry cityRegistry;
    private final OfferMarketPolicy marketPolicy;
    private final OfferRankingService ranking;
    private final MfgFeatureProperties features;
    private final OfferTaxonomyService taxonomy;

    public OfferSearchService(
        OfferCandidateRepository candidates,
        OfferLifecycleProperties properties,
        CityRegistry cityRegistry,
        OfferMarketPolicy marketPolicy,
        OfferRankingService ranking,
        MfgFeatureProperties features,
        OfferTaxonomyService taxonomy
    ) {
        this.candidates = candidates;
        this.properties = properties;
        this.cityRegistry = cityRegistry;
        this.marketPolicy = marketPolicy;
        this.ranking = ranking;
        this.features = features;
        this.taxonomy = taxonomy;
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
        return candidates
            .findCandidates(effective, ttl, MAX_CANDIDATES)
            .collectList()
            .flatMap(rows -> buildResponse(effective, rows, resolution, limit, offset, ttl, taxonomyEnabled));
    }

    private Mono<NearbySearchResponse> buildResponse(
        NearbyQuery effective,
        List<OfferSummary> rows,
        OfferMarketPolicy.MarketResolution resolution,
        int limit,
        int offset,
        int ttl,
        boolean taxonomyEnabled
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

        Mono<List<OfferSummary>> enrichedPage;
        if (taxonomyEnabled && !page.isEmpty()) {
            List<Long> pageIds = page.stream().map(OfferSummary::id).toList();
            enrichedPage = taxonomy
                .views(pageIds)
                .map(views ->
                    page
                        .stream()
                        .map(offer -> withTaxonomy(offer, views.getOrDefault(offer.id(), OfferTaxonomyView.empty())))
                        .toList()
                );
        } else {
            enrichedPage = Mono.just(page);
        }
        Mono<FacetCounts> facets = taxonomyEnabled
            ? taxonomy.facets(effective, ttl)
            : Mono.just(new FacetCounts(List.of(), List.of()));
        int taxonomyVersion = taxonomyEnabled ? OfferTaxonomyClassifier.VERSION : TAXONOMY_VERSION_OFF;
        int total = eligible.size();
        return Mono.zip(enrichedPage, facets).map(tuple -> {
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
            int returned = enriched.size();
            boolean hasMore = offset + returned < total;
            int nextOffset = offset + returned;
            AppliedFilters applied = new AppliedFilters(
                List.copyOf(effective.appliedCategoryCodes()),
                List.copyOf(effective.appliedOfferTypeCodes()),
                List.copyOf(effective.merchantIds()),
                List.copyOf(effective.issuers())
            );
            return new NearbySearchResponse(
                List.copyOf(nearby),
                List.copyOf(online),
                List.of(),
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
                tuple.getT2()
            );
        });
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
            row.anchorType()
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
            row.anchorType()
        );
    }

    /**
     * Picks one winner per serving dedupe key: the row that sorts first under {@link #RANK_ORDER}. Returns the
     * winners as a mutable list so the pipeline can enrich and rank them deterministically.
     */
    private static List<OfferSummary> dedupeByRank(List<OfferSummary> rows) {
        List<OfferSummary> ranked = new ArrayList<>(rows);
        ranked.sort(RANK_ORDER);
        Map<String, OfferSummary> winners = new LinkedHashMap<>();
        for (OfferSummary row : ranked) {
            winners.putIfAbsent(OfferRankingService.servingDedupeKey(row), row);
        }
        return new ArrayList<>(winners.values());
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
}
