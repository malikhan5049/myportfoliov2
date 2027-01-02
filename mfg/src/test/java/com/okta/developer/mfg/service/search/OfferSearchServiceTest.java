package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.config.OfferSearchProperties;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCandidateRepository;
import com.okta.developer.mfg.repository.OfferMatchRepository;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.matching.CityResolver;
import com.okta.developer.mfg.service.matching.NearbyBusinessService;
import com.okta.developer.mfg.service.matching.OfferMatchService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class OfferSearchServiceTest {

    private static final double LAT = 24.7136;
    private static final double LON = 46.6753;
    private static final int RADIUS_METRES = 5_000;

    private OfferCandidateRepository candidates;
    private OfferLifecycleProperties properties;
    private OfferSearchProperties searchProperties;
    private CityRegistry cityRegistry;
    private OfferMarketPolicy marketPolicy;
    private OfferRankingService ranking;
    private MfgFeatureProperties features;
    private OfferTaxonomyService taxonomy;
    private NearbyBusinessService nearbyBusiness;
    private OfferMatchService matchService;
    private OfferMatchRepository matchProfiles;
    private CityResolver cityResolver;
    private OfferSearchMetrics metrics;
    private OfferSearchService service;

    @BeforeEach
    void setUp() {
        candidates = mock(OfferCandidateRepository.class);
        properties = mock(OfferLifecycleProperties.class);
        cityRegistry = mock(CityRegistry.class);
        marketPolicy = mock(OfferMarketPolicy.class);
        ranking = mock(OfferRankingService.class);
        features = mock(MfgFeatureProperties.class);
        taxonomy = mock(OfferTaxonomyService.class);
        nearbyBusiness = mock(NearbyBusinessService.class);
        matchService = mock(OfferMatchService.class);
        matchProfiles = mock(OfferMatchRepository.class);
        cityResolver = mock(CityResolver.class);
        metrics = mock(OfferSearchMetrics.class);

        when(properties.freshnessTtlDays()).thenReturn(7);
        when(marketPolicy.resolve(anyDouble(), anyDouble(), any()))
            .thenReturn(new OfferMarketPolicy.MarketResolution(true, "SA"));
        when(cityRegistry.cities()).thenReturn(List.of());
        when(features.taxonomyEnabled()).thenReturn(false);
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(false);
        when(candidates.countFreshnessExcludedBySource(anyInt())).thenReturn(Mono.just(Map.of()));
        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        when(candidates.findMatchingCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        when(candidates.countLegacyEligibleCandidates(any(), anyInt())).thenReturn(Mono.just(0L));
        when(candidates.findMatchingCityKeys(any(), anyInt())).thenReturn(Flux.empty());
        when(candidates.countMatchingEligibleCandidates(any(), anyInt(), any())).thenReturn(Mono.just(0L));
        when(ranking.rank(anyList(), any())).thenReturn(List.of());
        when(ranking.diversify(anyList(), anyInt())).thenReturn(List.of());
        when(ranking.page(anyList(), anyInt(), anyInt())).thenReturn(List.of());
        when(matchProfiles.findProfiles(any())).thenReturn(Mono.just(Map.of()));
        when(nearbyBusiness.findWithinLocalBranches(anyDouble(), anyDouble(), anyInt()))
            .thenReturn(Mono.just(List.of()));

        searchProperties = new OfferSearchProperties(Duration.ofSeconds(5), 32, Duration.ofSeconds(1));
        service = serviceWith(searchProperties);
    }

    private OfferSearchService serviceWith(OfferSearchProperties search) {
        return new OfferSearchService(
            candidates,
            properties,
            search,
            cityRegistry,
            marketPolicy,
            ranking,
            features,
            taxonomy,
            nearbyBusiness,
            matchService,
            matchProfiles,
            cityResolver,
            metrics
        );
    }

    private static NearbyQuery query(int limit, int offset) {
        return new NearbyQuery(LAT, LON, RADIUS_METRES, null, null, limit).withOffset(offset);
    }

    @Test
    void candidate_cap_keeps_the_default_window_and_grows_with_deeper_offsets_up_to_max_candidates() {
        assertThat(OfferSearchService.candidateCap(6, 0)).isEqualTo(500);
        assertThat(OfferSearchService.candidateCap(50, 0)).isEqualTo(500);
        assertThat(OfferSearchService.candidateCap(200, 0)).isEqualTo(500);
        assertThat(OfferSearchService.candidateCap(50, 100)).isEqualTo(600);
        assertThat(OfferSearchService.candidateCap(200, 2_000)).isEqualTo(2_000);
    }

    @Test
    void total_is_the_true_uncapped_count_not_the_candidate_window_size() {
        when(candidates.countLegacyEligibleCandidates(any(), eq(7))).thenReturn(Mono.just(1_234L));
        when(candidates.findCandidates(any(), eq(7), eq(500)))
            .thenReturn(Flux.range(0, 500).map(index -> onlineOffer((long) index)));
        when(ranking.rank(anyList(), any())).thenAnswer(invocation -> {
            List<OfferSummary> input = invocation.getArgument(0);
            return List.copyOf(input);
        });
        when(ranking.diversify(anyList(), anyInt())).thenAnswer(invocation -> {
            List<OfferSummary> input = invocation.getArgument(0);
            return List.copyOf(input);
        });
        when(ranking.page(anyList(), anyInt(), anyInt())).thenAnswer(invocation -> {
            List<OfferSummary> input = invocation.getArgument(0);
            int pageOffset = invocation.getArgument(1);
            int pageLimit = invocation.getArgument(2);
            if (pageLimit <= 0 || pageOffset >= input.size()) {
                return List.of();
            }
            return List.copyOf(input.subList(pageOffset, Math.min(input.size(), pageOffset + pageLimit)));
        });

        NearbySearchResponse response = service.search(query(50, 0)).block();

        assertThat(response).isNotNull();
        assertThat(response.total()).isEqualTo(1_234);
        assertThat(response.total()).isGreaterThan(500);
        assertThat(response.returned()).isEqualTo(50);
        assertThat(response.online()).hasSize(50);
        assertThat(response.hasMore()).isTrue();
        assertThat(response.nextOffset()).isEqualTo(50);
        verify(candidates).countLegacyEligibleCandidates(any(), eq(7));
    }

    @Test
    void radius_change_changes_total_from_the_repository_count() {
        when(candidates.countLegacyEligibleCandidates(any(), eq(7))).thenAnswer(invocation -> {
            NearbyQuery captured = invocation.getArgument(0);
            long total = captured != null && captured.radiusMetres() == 12_000 ? 2_400L : 800L;
            return Mono.just(total);
        });

        NearbySearchResponse small = service.search(query(6, 0)).block();
        NearbySearchResponse large = service.search(new NearbyQuery(LAT, LON, 12_000, null, null, 6)).block();

        assertThat(small).isNotNull();
        assertThat(large).isNotNull();
        assertThat(small.total()).isEqualTo(800);
        assertThat(large.total()).isEqualTo(2_400);
    }

    @Test
    void matching_search_uses_the_true_count_and_resolves_city_eligibility_from_distinct_city_keys() {
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(true);
        when(candidates.findMatchingCityKeys(any(), eq(7))).thenReturn(Flux.just("RIYADH", "JEDDAH", "MECCA"));
        when(cityResolver.resolve(eq("RIYADH"), eq(LAT), eq(LON)))
            .thenReturn(Mono.just(new CityResolver.CityResolution("RIYADH", true, true)));
        when(cityResolver.resolve(eq("JEDDAH"), eq(LAT), eq(LON)))
            .thenReturn(Mono.just(new CityResolver.CityResolution("JEDDAH", false, false)));
        when(cityResolver.resolve(eq("MECCA"), eq(LAT), eq(LON)))
            .thenReturn(Mono.just(new CityResolver.CityResolution("MECCA", false, false)));
        when(candidates.countMatchingEligibleCandidates(any(), eq(7), any())).thenReturn(Mono.just(742L));

        NearbySearchResponse response = service.search(query(6, 0)).block();

        assertThat(response).isNotNull();
        assertThat(response.total()).isEqualTo(742);
        ArgumentCaptor<Collection<String>> eligibleKeys = ArgumentCaptor.forClass(Collection.class);
        verify(candidates).countMatchingEligibleCandidates(any(), eq(7), eligibleKeys.capture());
        assertThat(eligibleKeys.getValue()).containsExactly("RIYADH");
    }

    @Test
    void empty_page_beyond_the_servable_window_does_not_report_has_more_even_when_true_total_is_larger() {
        when(candidates.countLegacyEligibleCandidates(any(), eq(7))).thenReturn(Mono.just(5_000L));
        when(candidates.findCandidates(any(), eq(7), anyInt())).thenReturn(Flux.empty());

        NearbySearchResponse response = service.search(query(6, 1_500)).block();

        assertThat(response).isNotNull();
        assertThat(response.total()).isEqualTo(5_000);
        assertThat(response.returned()).isZero();
        assertThat(response.hasMore()).isFalse();
        verify(candidates).findCandidates(any(), eq(7), eq(2_000));
    }

    @Test
    void duplicate_dedupe_key_prefers_affiliate_offer_in_both_input_orders() {
        OfferSummary nonAffiliate = dedupeCandidate(1L, "same-key", false, null);
        OfferSummary affiliate = dedupeCandidate(2L, "same-key", true, "amazon-sa");

        assertThat(OfferSearchService.dedupeByRank(List.of(nonAffiliate, affiliate)))
            .extracting(OfferSummary::id)
            .containsExactly(2L);
        assertThat(OfferSearchService.dedupeByRank(List.of(affiliate, nonAffiliate)))
            .extracting(OfferSummary::id)
            .containsExactly(2L);
    }

    private static OfferSummary dedupeCandidate(long id, String dedupeKey, boolean disclosure, String program) {
        OfferSummary offer = mock(OfferSummary.class);
        when(offer.id()).thenReturn(id);
        when(offer.sourceId()).thenReturn("SEED");
        when(offer.sourcePriority()).thenReturn(100);
        when(offer.dedupeKey()).thenReturn(dedupeKey);
        when(offer.lastVerifiedAt()).thenReturn(java.time.Instant.parse("2027-01-01T00:00:00Z"));
        when(offer.distanceMetres()).thenReturn(null);
        when(offer.affiliateDisclosure()).thenReturn(disclosure);
        when(offer.affiliateProgram()).thenReturn(program);
        return offer;
    }

    private static OfferSummary onlineOffer(long id) {
        OfferSummary offer = mock(OfferSummary.class);
        when(offer.id()).thenReturn(id);
        when(offer.channel()).thenReturn(OfferChannel.ONLINE);
        when(offer.sourceId()).thenReturn("source-a");
        when(offer.sourcePriority()).thenReturn(100);
        when(offer.dedupeKey()).thenReturn("dedupe-" + id);
        return offer;
    }

    @Test
    void search_requests_bounded_candidate_window_when_matching_enabled() {
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(true);

        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(candidates).findMatchingCandidates(any(), eq(7), eq(500));
        verify(candidates, never()).findMatchingCandidates(any(), anyInt(), eq(2000));
        verify(candidates, never()).findCandidates(any(), anyInt(), anyInt());
    }

    @Test
    void search_requests_bounded_candidate_window_when_matching_disabled() {
        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(candidates).findCandidates(any(), eq(7), eq(500));
        verify(candidates, never()).findCandidates(any(), anyInt(), eq(2000));
        verify(candidates, never()).findMatchingCandidates(any(), anyInt(), anyInt());
    }

    @Test
    void search_uses_local_branches_only_when_matching_enabled() {
        when(features.nearbyBusinessMatchingEnabled()).thenReturn(true);

        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(nearbyBusiness).findWithinLocalBranches(eq(LAT), eq(LON), eq(RADIUS_METRES));
        verify(nearbyBusiness, never()).findWithin(anyDouble(), anyDouble(), anyInt());
    }

    @Test
    void records_freshness_excluded_count_on_every_search_for_observability_accuracy() {
        when(candidates.countFreshnessExcludedBySource(7))
            .thenReturn(Mono.just(Map.of("source-a", 2L)));

        NearbyQuery request = query(6, 0);
        service.search(request).block();
        service.search(request).block();

        verify(candidates, times(2)).countFreshnessExcludedBySource(7);
        verify(metrics, times(2)).recordFreshnessExcluded("source-a");
    }

    @Test
    void records_candidate_fetch_build_response_and_total_phase_timers() {
        assertThat(service.search(query(6, 0)).block()).isNotNull();

        verify(metrics).recordPhase(eq("candidate_fetch"), any(Duration.class));
        verify(metrics).recordPhase(eq("build_response"), any(Duration.class));
        verify(metrics).recordPhase(eq("total"), any(Duration.class));
    }

    @Test
    void bulkhead_rejects_concurrent_search_with_503_and_records_busy_rejection() {
        service = serviceWith(new OfferSearchProperties(Duration.ofSeconds(5), 1, Duration.ofSeconds(1)));
        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.never());

        Disposable held = service.search(query(6, 0)).subscribe();

        Throwable error = catchThrowable(() -> service.search(query(6, 0)).block());
        assertThat(error).isInstanceOf(ResponseStatusException.class);
        ResponseStatusException status = (ResponseStatusException) error;
        assertThat(status.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(status.getReason()).isEqualTo("search_busy");
        verify(metrics).recordRejected("busy");

        held.dispose();

        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        assertThat(service.search(query(6, 0)).block()).isNotNull();
    }

    @Test
    void overall_timeout_maps_to_504_search_timeout_and_releases_the_bulkhead() {
        service = serviceWith(new OfferSearchProperties(Duration.ofMillis(50), 1, Duration.ofMillis(10)));
        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.never());

        Throwable error = catchThrowable(() -> service.search(query(6, 0)).block());
        assertThat(error).isInstanceOf(ResponseStatusException.class);
        ResponseStatusException status = (ResponseStatusException) error;
        assertThat(status.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(status.getReason()).isEqualTo("search_timeout");
        verify(metrics).recordTimeout();

        when(candidates.findCandidates(any(), anyInt(), anyInt())).thenReturn(Flux.empty());
        assertThat(service.search(query(6, 0)).block()).isNotNull();
    }
}
