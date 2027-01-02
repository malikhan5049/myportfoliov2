package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.BankInsightRow;
import com.okta.developer.mfg.repository.FacetEntry;
import com.okta.developer.mfg.repository.OfferInsightsAggregate;
import com.okta.developer.mfg.repository.OfferInsightsRepository;
import com.okta.developer.mfg.repository.OfferInsightsSnapshotRepository;
import com.okta.developer.mfg.repository.OfferInsightsSnapshotRepository.SnapshotRow;
import com.okta.developer.mfg.repository.StoreInsightRow;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class OfferInsightsSnapshotServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-01T12:00:00.123Z");
    private static final int FRESHNESS_TTL_DAYS = 7;

    private static final OfferInsightsAggregate GLOBAL_AGGREGATE = new OfferInsightsAggregate(
        3L,
        List.of(new BankInsightRow("SAIB", 2L, 1L)),
        List.of(new StoreInsightRow(42L, "lulu", "lulu", "LuLu", "LuLu AR", 2L)),
        List.of(new FacetEntry("food_drink.grocery", 2L)),
        List.of(new FacetEntry("coupon_code", 1L))
    );

    private static final OfferInsightsAggregate SA_AGGREGATE = new OfferInsightsAggregate(
        1L,
        List.of(new BankInsightRow("SAIB", 1L, 1L)),
        List.of(new StoreInsightRow(42L, "lulu", "lulu", "LuLu", "LuLu AR", 1L)),
        List.of(new FacetEntry("food_drink.grocery", 1L)),
        List.of(new FacetEntry("coupon_code", 1L))
    );

    private final OfferInsightsSnapshotRepository snapshots = mock(OfferInsightsSnapshotRepository.class);
    private final OfferInsightsRepository insights = mock(OfferInsightsRepository.class);
    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final TestClock clock = new TestClock(NOW);
    private OfferInsightsSnapshotService service;

    @BeforeEach
    void setUp() {
        service = new OfferInsightsSnapshotService(
            snapshots,
            insights,
            lifecycle(),
            features(true),
            objectMapper,
            clock
        );
    }

    @Test
    void refresh_computes_global_and_country_snapshots_and_upserts_each_with_the_clock_instant() throws Exception {
        when(insights.aggregate(org.mockito.ArgumentMatchers.isNull(), eq(FRESHNESS_TTL_DAYS)))
            .thenReturn(Mono.just(GLOBAL_AGGREGATE));
        when(insights.aggregate("SA", FRESHNESS_TTL_DAYS)).thenReturn(Mono.just(SA_AGGREGATE));
        when(insights.aggregate("AE", FRESHNESS_TTL_DAYS)).thenReturn(Mono.just(GLOBAL_AGGREGATE));
        when(snapshots.findActiveCountryCodes(FRESHNESS_TTL_DAYS)).thenReturn(Mono.just(List.of("SA", "AE")));
        when(snapshots.upsert(anyString(), anyString(), any())).thenReturn(Mono.empty());

        StepVerifier.create(service.refresh()).verifyComplete();

        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> payloads = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Instant> generatedAt = ArgumentCaptor.forClass(Instant.class);
        verify(snapshots, times(3)).upsert(keys.capture(), payloads.capture(), generatedAt.capture());
        assertThat(keys.getAllValues()).containsExactly("ALL", "COUNTRY:SA", "COUNTRY:AE");
        assertThat(generatedAt.getAllValues()).containsOnly(NOW);

        OfferInsightsResponse global = objectMapper.readValue(payloads.getAllValues().get(0), OfferInsightsResponse.class);
        assertThat(global.scope()).isEqualTo("ALL_ACTIVE");
        assertThat(global.asOf()).isEqualTo(Instant.parse("2027-01-01T12:00:00Z"));
        assertThat(global.totalOffers()).isEqualTo(3L);
        assertThat(global.totalStores()).isEqualTo(1L);
        assertThat(global.totalIssuers()).isEqualTo(1L);
        assertThat(global.banks()).containsExactly(new OfferInsightsResponse.BankInsight("SAIB", 2L, 1L));
        assertThat(global.stores())
            .containsExactly(new OfferInsightsResponse.StoreInsight(42L, "lulu", "lulu", "LuLu", "LuLu AR", 2L));
        assertThat(global.categories()).containsExactly(new OfferInsightsResponse.TermInsight("food_drink.grocery", 2L));
        assertThat(global.offerTypes()).containsExactly(new OfferInsightsResponse.TermInsight("coupon_code", 1L));

        OfferInsightsResponse sa = objectMapper.readValue(payloads.getAllValues().get(1), OfferInsightsResponse.class);
        assertThat(sa.totalOffers()).isEqualTo(1L);
        assertThat(sa.banks()).containsExactly(new OfferInsightsResponse.BankInsight("SAIB", 1L, 1L));

        verify(insights).aggregate(null, FRESHNESS_TTL_DAYS);
        verify(insights).aggregate("SA", FRESHNESS_TTL_DAYS);
        verify(insights).aggregate("AE", FRESHNESS_TTL_DAYS);
        verify(snapshots).findActiveCountryCodes(FRESHNESS_TTL_DAYS);
    }

    @Test
    void refresh_with_taxonomy_flag_off_stores_empty_categories_and_offer_types() throws Exception {
        OfferInsightsSnapshotService noTaxonomy = new OfferInsightsSnapshotService(
            snapshots,
            insights,
            lifecycle(),
            features(false),
            objectMapper,
            clock
        );
        when(insights.aggregate(org.mockito.ArgumentMatchers.isNull(), eq(FRESHNESS_TTL_DAYS)))
            .thenReturn(Mono.just(GLOBAL_AGGREGATE));
        when(snapshots.findActiveCountryCodes(FRESHNESS_TTL_DAYS)).thenReturn(Mono.just(List.of()));
        when(snapshots.upsert(anyString(), anyString(), any())).thenReturn(Mono.empty());

        StepVerifier.create(noTaxonomy.refresh()).verifyComplete();

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(snapshots).upsert(eq("ALL"), payload.capture(), eq(NOW));
        OfferInsightsResponse global = objectMapper.readValue(payload.getValue(), OfferInsightsResponse.class);
        assertThat(global.categories()).isEmpty();
        assertThat(global.offerTypes()).isEmpty();
        assertThat(global.totalOffers()).isEqualTo(3L);
    }

    @Test
    void read_returns_a_fresh_snapshot_payload() throws Exception {
        OfferInsightsResponse stored = new OfferInsightsResponse(
            "ALL_ACTIVE",
            NOW.minusSeconds(60),
            3L,
            1L,
            1L,
            List.of(new OfferInsightsResponse.BankInsight("SAIB", 2L, 1L)),
            List.of(new OfferInsightsResponse.StoreInsight(42L, "lulu", "lulu", "LuLu", "LuLu AR", 2L)),
            List.of(new OfferInsightsResponse.TermInsight("food_drink.grocery", 2L)),
            List.of(new OfferInsightsResponse.TermInsight("coupon_code", 1L))
        );
        String payload = objectMapper.writeValueAsString(stored);
        when(snapshots.findByScopeKey("ALL"))
            .thenReturn(Mono.just(new SnapshotRow("ALL", payload, NOW.minus(Duration.ofMinutes(14)))));
        when(snapshots.findByScopeKey("COUNTRY:SA"))
            .thenReturn(Mono.just(new SnapshotRow("COUNTRY:SA", payload, NOW.minus(Duration.ofMinutes(1)))));

        OfferInsightsResponse global = service.read(null).block();
        assertThat(global).isEqualTo(stored);

        OfferInsightsResponse sa = service.read("sa").block();
        assertThat(sa).isEqualTo(stored);
        verify(snapshots).findByScopeKey("ALL");
        verify(snapshots).findByScopeKey("COUNTRY:SA");
    }

    @Test
    void read_returns_empty_for_a_missing_snapshot() {
        when(snapshots.findByScopeKey(anyString())).thenReturn(Mono.empty());

        StepVerifier.create(service.read(null)).verifyComplete();
        StepVerifier.create(service.read("SA")).verifyComplete();

        verify(snapshots).findByScopeKey("ALL");
        verify(snapshots).findByScopeKey("COUNTRY:SA");
    }

    @Test
    void read_returns_empty_when_the_snapshot_is_stale() throws Exception {
        String payload = objectMapper.writeValueAsString(
            new OfferInsightsResponse("ALL_ACTIVE", NOW, 3L, 0L, 0L, List.of(), List.of(), List.of(), List.of())
        );
        when(snapshots.findByScopeKey("ALL"))
            .thenReturn(Mono.just(new SnapshotRow("ALL", payload, NOW.minus(Duration.ofMinutes(15)))));
        when(snapshots.findByScopeKey("COUNTRY:AE"))
            .thenReturn(Mono.just(new SnapshotRow("COUNTRY:AE", payload, NOW.minus(Duration.ofHours(1)))));

        StepVerifier.create(service.read(null)).verifyComplete();
        StepVerifier.create(service.read("AE")).verifyComplete();
    }

    @Test
    void read_treats_a_corrupt_payload_as_a_miss() {
        when(snapshots.findByScopeKey("ALL"))
            .thenReturn(Mono.just(new SnapshotRow("ALL", "{not-json", NOW.minus(Duration.ofMinutes(1)))));

        StepVerifier.create(service.read(null)).verifyComplete();
    }

    @Test
    void read_treats_a_repository_error_as_a_miss() {
        when(snapshots.findByScopeKey("ALL")).thenReturn(Mono.error(new IllegalStateException("db error")));

        StepVerifier.create(service.read(null)).verifyComplete();
    }

    @Test
    void scope_keys_use_all_and_uppercase_country_prefix() {
        assertThat(OfferInsightsSnapshotService.scopeKey(null)).isEqualTo("ALL");
        assertThat(OfferInsightsSnapshotService.scopeKey("SA")).isEqualTo("COUNTRY:SA");
        assertThat(OfferInsightsSnapshotService.scopeKey(" sa ")).isEqualTo("COUNTRY:SA");
        verify(snapshots, never()).findByScopeKey(anyString());
    }

    private static OfferLifecycleProperties lifecycle() {
        return new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            "",
            FRESHNESS_TTL_DAYS,
            3,
            Duration.ofSeconds(30),
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            200,
            Duration.ofMinutes(2)
        );
    }

    private static MfgFeatureProperties features(boolean taxonomy) {
        return new MfgFeatureProperties(
            new MfgFeatureProperties.Toggle(taxonomy),
            new MfgFeatureProperties.Toggle(false),
            new MfgFeatureProperties.Toggle(true)
        );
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
