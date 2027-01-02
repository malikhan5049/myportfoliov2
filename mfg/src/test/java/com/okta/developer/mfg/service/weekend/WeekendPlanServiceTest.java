package com.okta.developer.mfg.service.weekend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.repository.AppliedFilters;
import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.repository.OfferCategoryTerm;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.repository.WeekendOfferWindow;
import com.okta.developer.mfg.repository.WeekendOfferWindowRepository;
import com.okta.developer.mfg.service.search.NearbySearchResponse;
import com.okta.developer.mfg.service.search.OfferSearchService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

class WeekendPlanServiceTest {

    private static final Instant WINDOW_START = Instant.parse("2027-01-08T00:00:00Z");
    private static final Instant WINDOW_END = Instant.parse("2027-01-10T00:00:00Z");

    @Test
    void default_window_empty_candidates_and_defaults() {
        TestClock clock = new TestClock(Instant.parse("2027-01-06T10:00:00Z"));
        OfferSearchService search = mock(OfferSearchService.class);
        WeekendOfferWindowRepository windows = mock(WeekendOfferWindowRepository.class);
        when(search.search(any())).thenReturn(Mono.just(response(List.of())));
        WeekendPlanService service = new WeekendPlanService(search, windows, new WeekendPlanGenerator(), clock);

        WeekendPlanResponse result = service
            .plans(new WeekendRequest(24.7136, 46.6753, null, null, null, null, null, null, null, null, null))
            .block();

        assertThat(result).isNotNull();
        assertThat(result.generatedAt()).isEqualTo(Instant.parse("2027-01-06T10:00:00Z"));
        assertThat(result.windowStart()).isEqualTo(WINDOW_START);
        assertThat(result.windowEnd()).isEqualTo(WINDOW_END);
        assertThat(result.radiusKm()).isEqualTo(10);
        assertThat(result.categories()).containsExactly("DINING", "KIDS", "CINEMA", "SHOPPING", "PARKS");
        assertThat(result.missingCategories()).containsExactly("DINING", "KIDS", "CINEMA", "SHOPPING", "PARKS");
        assertThat(result.plans()).isEmpty();
        assertThat(result.withinBudget()).isNull();

        ArgumentCaptor<NearbyQuery> queryCaptor = ArgumentCaptor.forClass(NearbyQuery.class);
        verify(search).search(queryCaptor.capture());
        assertThat(queryCaptor.getValue().latitude()).isEqualTo(24.7136);
        assertThat(queryCaptor.getValue().longitude()).isEqualTo(46.6753);
        assertThat(queryCaptor.getValue().radiusMetres()).isEqualTo(10_000);
        assertThat(queryCaptor.getValue().limit()).isEqualTo(200);
    }

    @Test
    void filters_expired_and_window_invalid_offers_and_reports_missing_category() {
        TestClock clock = new TestClock(Instant.parse("2027-01-06T10:00:00Z"));
        OfferSearchService search = mock(OfferSearchService.class);
        WeekendOfferWindowRepository windows = mock(WeekendOfferWindowRepository.class);
        List<OfferSummary> offers = List.of(
            new OfferBuilder().id(1).category(WeekendCategory.DINING).validTo("2027-01-08").build(),
            new OfferBuilder().id(2).category(WeekendCategory.DINING).validTo("2027-01-09").build(),
            new OfferBuilder().id(3).category(WeekendCategory.CINEMA).build(),
            new OfferBuilder().id(4).category(WeekendCategory.CINEMA).build()
        );
        when(search.search(any())).thenReturn(Mono.just(response(offers)));
        Map<Long, List<WeekendOfferWindow>> windowMap = Map.of(
            3L,
            List.of(new WeekendOfferWindow(3L, null, null, "FRI,SAT", LocalTime.of(10, 0), LocalTime.of(22, 0), "Asia/Riyadh")),
            4L,
            List.of(new WeekendOfferWindow(4L, null, null, "MON", LocalTime.of(10, 0), LocalTime.of(22, 0), "Asia/Riyadh"))
        );
        when(windows.findByOfferIds(any())).thenReturn(Mono.just(windowMap));
        WeekendPlanService service = new WeekendPlanService(search, windows, new WeekendPlanGenerator(), clock);

        WeekendPlanResponse result = service
            .plans(
                new WeekendRequest(
                    24.7136,
                    46.6753,
                    null,
                    WINDOW_START.toString(),
                    WINDOW_END.toString(),
                    List.of("DINING", "CINEMA", "PARKS"),
                    null,
                    null,
                    null,
                    null,
                    null
                )
            )
            .block();

        assertThat(result).isNotNull();
        assertThat(result.categories()).containsExactly("DINING", "CINEMA", "PARKS");
        assertThat(result.missingCategories()).containsExactly("PARKS");
        assertThat(result.plans()).hasSize(1);
        assertThat(result.plans().get(0).stops()).extracting(stop -> stop.offerId()).containsExactlyInAnyOrder(2L, 3L);
        assertThat(result.plans().get(0).stops())
            .filteredOn(stop -> stop.offerId() == 2L)
            .singleElement()
            .satisfies(stop -> assertThat(stop.expiresDuringWindow()).isTrue());
        assertThat(result.plans().get(0).stops())
            .filteredOn(stop -> stop.offerId() == 3L)
            .singleElement()
            .satisfies(stop -> assertThat(stop.expiresDuringWindow()).isFalse());
    }

    @Test
    void validates_inputs_with_bad_request() {
        TestClock clock = new TestClock(Instant.parse("2027-01-06T10:00:00Z"));
        OfferSearchService search = mock(OfferSearchService.class);
        WeekendOfferWindowRepository windows = mock(WeekendOfferWindowRepository.class);
        WeekendPlanService service = new WeekendPlanService(search, windows, new WeekendPlanGenerator(), clock);

        List<WeekendRequest> invalid = List.of(
            new WeekendRequest(null, 46.6753, null, null, null, null, null, null, null, null, null),
            new WeekendRequest(91.0, 46.6753, null, null, null, null, null, null, null, null, null),
            new WeekendRequest(24.7136, 181.0, null, null, null, null, null, null, null, null, null),
            new WeekendRequest(24.7136, 46.6753, null, WINDOW_START.toString(), null, null, null, null, null, null, null),
            new WeekendRequest(
                24.7136,
                46.6753,
                null,
                WINDOW_END.toString(),
                WINDOW_START.toString(),
                null,
                null,
                null,
                null,
                null,
                null
            ),
            new WeekendRequest(24.7136, 46.6753, null, "not-an-instant", WINDOW_END.toString(), null, null, null, null, null, null),
            new WeekendRequest(24.7136, 46.6753, null, null, null, List.of("CAR_WASH"), null, null, null, null, null),
            new WeekendRequest(24.7136, 46.6753, null, null, null, List.of("GROCERIES"), null, null, null, null, null),
            new WeekendRequest(24.7136, 46.6753, null, null, null, List.of("UNKNOWN"), null, null, null, null, null),
            new WeekendRequest(24.7136, 46.6753, null, null, null, null, null, null, null, null, List.of("AGE_99")),
            new WeekendRequest(24.7136, 46.6753, null, null, null, null, null, null, new BigDecimal("-1"), null, null),
            new WeekendRequest(24.7136, 46.6753, null, null, null, null, null, null, null, 0, null)
        );
        for (WeekendRequest request : invalid) {
            assertThatThrownBy(() -> service.plans(request))
                .as("request must be rejected: %s", request)
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
    }

    @Test
    void clamps_radius_plan_and_stop_counts_and_echoes_family_inputs() {
        TestClock clock = new TestClock(Instant.parse("2027-01-06T10:00:00Z"));
        OfferSearchService search = mock(OfferSearchService.class);
        WeekendOfferWindowRepository windows = mock(WeekendOfferWindowRepository.class);
        when(windows.findByOfferIds(any())).thenReturn(Mono.just(Map.of()));

        List<OfferSummary> clusterOffers = new ArrayList<>();
        long id = 1;
        for (int cluster = 0; cluster < 3; cluster++) {
            double lat = 24.70 + cluster * 0.10;
            double lon = 46.70 + cluster * 0.10;
            for (WeekendCategory category : WeekendCategory.all()) {
                clusterOffers.add(
                    new OfferBuilder().id(id).category(category).at(lat + id * 0.0001, lon + id * 0.0001).build()
                );
                id++;
            }
        }
        when(search.search(any())).thenReturn(Mono.just(response(clusterOffers)));
        WeekendPlanService service = new WeekendPlanService(search, windows, new WeekendPlanGenerator(), clock);

        WeekendPlanResponse result = service
            .plans(
                new WeekendRequest(
                    24.70,
                    46.70,
                    999,
                    null,
                    null,
                    List.of("dining,cinema", "DINING"),
                    null,
                    99,
                    new BigDecimal("100"),
                    3,
                    List.of("age_4_7,AGE_0_3", "AGE_4_7")
                )
            )
            .block();

        assertThat(result).isNotNull();
        assertThat(result.radiusKm()).isEqualTo(50);
        assertThat(result.categories()).containsExactly("DINING", "CINEMA");
        assertThat(result.familySize()).isEqualTo(3);
        assertThat(result.kidsAgeBands()).containsExactly("AGE_4_7", "AGE_0_3");
        assertThat(result.budget()).isEqualByComparingTo("100");
        assertThat(result.plans()).hasSize(3);
        assertThat(result.plans()).allSatisfy(plan -> assertThat(plan.stops()).hasSize(2));

        ArgumentCaptor<NearbyQuery> queryCaptor = ArgumentCaptor.forClass(NearbyQuery.class);
        verify(search).search(queryCaptor.capture());
        assertThat(queryCaptor.getValue().radiusMetres()).isEqualTo(50_000);

        when(search.search(any())).thenReturn(Mono.just(response(clusterOffers)));
        WeekendPlanResponse maximum = service
            .plans(new WeekendRequest(24.70, 46.70, 50, null, null, null, 99, 99, null, null, null))
            .block();
        assertThat(maximum).isNotNull();
        assertThat(maximum.plans()).hasSize(3);
        assertThat(maximum.plans()).allSatisfy(plan -> assertThat(plan.stops()).hasSize(4));

        when(search.search(any())).thenReturn(Mono.just(response(clusterOffers)));
        WeekendPlanResponse minimum = service
            .plans(new WeekendRequest(24.70, 46.70, -5, null, null, null, 1, 1, null, null, null))
            .block();
        assertThat(minimum).isNotNull();
        assertThat(minimum.radiusKm()).isEqualTo(1);
        assertThat(minimum.plans()).hasSize(2);
        assertThat(minimum.plans()).allSatisfy(plan -> assertThat(plan.stops()).hasSize(2));
    }

    private static NearbySearchResponse response(List<OfferSummary> offers) {
        return new NearbySearchResponse(
            offers,
            List.of(),
            List.of(),
            24.7136,
            46.6753,
            10_000,
            offers.size(),
            offers.size(),
            false,
            offers.size(),
            true,
            "SA",
            0,
            new AppliedFilters(List.of(), List.of(), List.of(), List.of()),
            new FacetCounts(List.of(), List.of())
        );
    }

    private static final class OfferBuilder {

        private long id = 1;
        private WeekendCategory category = WeekendCategory.DINING;
        private double lat = 24.7136;
        private double lon = 46.6753;
        private LocalDate validTo;

        OfferBuilder id(long id) {
            this.id = id;
            return this;
        }

        OfferBuilder category(WeekendCategory category) {
            this.category = category;
            return this;
        }

        OfferBuilder at(double lat, double lon) {
            this.lat = lat;
            this.lon = lon;
            return this;
        }

        OfferBuilder validTo(String validTo) {
            this.validTo = LocalDate.parse(validTo);
            return this;
        }

        OfferSummary build() {
            String term = switch (category) {
                case DINING -> "food_drink.dining";
                case KIDS -> "education_family.kids_activities";
                case CINEMA -> "entertainment.cinema";
                case SHOPPING -> "shopping.general";
                case PARKS -> "entertainment.attractions";
            };
            return new OfferSummary(
                id,
                "key-" + id,
                "Offer " + id,
                null,
                null,
                null,
                com.okta.developer.mfg.domain.enumeration.OfferCategory.OTHER,
                null,
                null,
                new BigDecimal("50"),
                null,
                "SAR",
                null,
                null,
                "merchant-" + id,
                "Merchant " + id,
                null,
                1L,
                "Address",
                "Riyadh",
                500d,
                "https://example.com/source",
                Instant.parse("2027-01-02T00:00:00Z"),
                null,
                null,
                null,
                null,
                null,
                null,
                validTo,
                lat,
                lon,
                null,
                null,
                null,
                "SA",
                "GLOBAL",
                "riyadh",
                "Test",
                null,
                null,
                100,
                "key-" + id,
                null,
                "TEST",
                List.of(),
                List.of(new OfferCategoryTerm(term, "DOMAIN", BigDecimal.ONE, true)),
                List.of(),
                null,
                null,
                "NONE"
            );
        }
    }

    private static final class TestClock extends Clock {

        private final AtomicReference<Instant> current;
        private final ZoneId zone = ZoneOffset.UTC;

        TestClock(Instant start) {
            this.current = new AtomicReference<>(start);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
