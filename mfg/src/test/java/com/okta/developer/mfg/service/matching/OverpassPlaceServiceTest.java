package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.BrandRepository;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import com.okta.developer.mfg.repository.OsmPlaceRow;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class OverpassPlaceServiceTest {

    private static final double LAT = 24.7136;
    private static final double LON = 46.6753;
    private static final Instant BASE = Instant.parse("2026-12-29T10:00:00Z");

    private static NearbyProperties overpassEnabled() {
        return new NearbyProperties(
            15000,
            new NearbyProperties.OverpassProperties(
                true,
                NearbyProperties.DEFAULT_OVERPASS_URL,
                24,
                7,
                4000,
                1,
                0L,
                120
            )
        );
    }

    private static BusinessPlace stalePlace() {
        return new BusinessPlace(
            null,
            null,
            "N",
            9001L,
            "LuLu",
            null,
            "lulu",
            "lulu",
            "food_drink.grocery",
            "example.test",
            "Somewhere",
            null,
            LAT,
            LON,
            "OSM",
            null
        );
    }

    @Test
    void cancelling_half_open_probe_releases_probe_and_limiter_permit() {
        MutableClock clock = new MutableClock(BASE);
        OverpassRateLimiter limiter = new OverpassRateLimiter(overpassEnabled(), clock);
        OverpassCircuitBreaker breaker = new OverpassCircuitBreaker(clock);
        for (int i = 0; i < 5; i++) {
            breaker.recordFailure();
        }
        clock.advance(Duration.ofSeconds(60));
        assertThat(breaker.stateCode()).isEqualTo(1);

        OverpassClient client = mock(OverpassClient.class);
        when(client.fetch(any())).thenReturn(Mono.never());
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        when(repository.findCells(any(), anyCollection())).thenReturn(Flux.empty());
        when(repository.findOsmPlacesInBox(any(), any())).thenReturn(Flux.empty());
        BrandRepository brands = mock(BrandRepository.class);
        when(brands.findAllAliases()).thenReturn(Flux.empty());
        OverpassPlaceService service = new OverpassPlaceService(
            client,
            repository,
            limiter,
            breaker,
            brands,
            overpassEnabled(),
            new SimpleMeterRegistry(),
            clock
        );

        Disposable probe = service.findPlaces(LAT, LON, 3_000).subscribe();
        probe.dispose();

        assertThat(breaker.stateCode()).isEqualTo(1);
        assertThat(breaker.allowRequest()).as("abandoned probe is re-claimable").isTrue();
        assertThat(breaker.allowRequest()).as("re-claimed probe blocks another").isFalse();
        breaker.recordSuccess();
        assertThatCode(() -> limiter.acquire().block()).as("limiter permit released on cancel").doesNotThrowAnyException();
        limiter.release().block();
    }

    @Test
    void late_joiner_on_cancelled_in_flight_completes_empty_within_timeout() {
        ConcurrentHashMap<String, OverpassPlaceService.InFlight> registry = new ConcurrentHashMap<>();
        OverpassPlaceService.InFlight flight = new OverpassPlaceService.InFlight("box-key", registry);
        registry.put("box-key", flight);

        Disposable leader = flight.join(Mono.never()).subscribe();
        assertThat(registry).containsKey("box-key");

        leader.dispose();

        assertThat(registry).doesNotContainKey("box-key");
        List<OsmPlaceRow> follower = flight.join(Mono.never()).block(Duration.ofSeconds(2));
        assertThat(follower).isNotNull().isEmpty();
    }

    @Test
    void follower_subscribing_just_after_leader_cancellation_completes_within_timeout() {
        MutableClock clock = new MutableClock(BASE);
        OverpassRateLimiter limiter = new OverpassRateLimiter(overpassEnabled(), clock);
        OverpassCircuitBreaker breaker = new OverpassCircuitBreaker(clock);
        OverpassClient client = mock(OverpassClient.class);
        AtomicInteger fetches = new AtomicInteger();
        when(client.fetch(any())).thenAnswer(invocation ->
            fetches.getAndIncrement() == 0
                ? Mono.never()
                : Mono.error(new OverpassClient.OverpassException(504, null))
        );
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        when(repository.findCells(any(), anyCollection())).thenReturn(Flux.empty());
        when(repository.findOsmPlacesInBox(any(), any())).thenReturn(Flux.empty());
        when(repository.upsertCells(any(), anyCollection(), any(), any(), any(), anyInt(), any())).thenReturn(Mono.empty());
        BrandRepository brands = mock(BrandRepository.class);
        OverpassPlaceService service = new OverpassPlaceService(
            client,
            repository,
            limiter,
            breaker,
            brands,
            overpassEnabled(),
            new SimpleMeterRegistry(),
            clock
        );

        Disposable leader = service.findPlaces(LAT, LON, 3_000).subscribe();
        leader.dispose();

        List<BusinessPlace> follower = service.findPlaces(LAT, LON, 3_000).block(Duration.ofSeconds(2));

        assertThat(follower).isNotNull().isEmpty();
        assertThat(fetches.get()).isEqualTo(2);
    }

    @Test
    void overpass_response_exception_is_provider_failure_and_degrades_to_cached_places() {
        MutableClock clock = new MutableClock(BASE);
        OverpassRateLimiter limiter = new OverpassRateLimiter(overpassEnabled(), clock);
        OverpassCircuitBreaker breaker = new OverpassCircuitBreaker(clock);
        for (int i = 0; i < 4; i++) {
            breaker.recordFailure();
        }

        OverpassClient client = mock(OverpassClient.class);
        when(client.fetch(any())).thenReturn(Mono.error(new OverpassResponseException("malformed body")));
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        when(repository.findCells(any(), anyCollection())).thenReturn(Flux.empty());
        BusinessPlace cached = stalePlace();
        when(repository.findOsmPlacesInBox(any(), any())).thenReturn(Flux.just(cached));
        when(repository.upsertCells(any(), anyCollection(), any(), any(), any(), anyInt(), any())).thenReturn(Mono.empty());
        BrandRepository brands = mock(BrandRepository.class);
        OverpassPlaceService service = new OverpassPlaceService(
            client,
            repository,
            limiter,
            breaker,
            brands,
            overpassEnabled(),
            new SimpleMeterRegistry(),
            clock
        );

        List<BusinessPlace> places = service.findPlaces(LAT, LON, 3_000).block();

        assertThat(places).containsExactly(cached);
        assertThat(breaker.isOpen()).as("response exception counts as a provider failure").isTrue();
        verify(repository).upsertCells(
            eq("OSM"),
            anyCollection(),
            eq("ERROR"),
            eq(clock.instant()),
            eq(clock.instant()),
            eq(0),
            eq("invalid_response")
        );
    }
}
