package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.BrandRepository;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.GeoBox;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import com.okta.developer.mfg.repository.NearbyGridCell;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuple2;

@IntegrationTest
@Import(OverpassPlaceServiceIT.ClockConfig.class)
@TestPropertySource(
    properties = {
        "mfg.nearby.overpass.enabled=true",
        "mfg.nearby.overpass.min-request-interval-millis=0",
        "mfg.nearby.overpass.max-requests-per-hour=120",
    }
)
class OverpassPlaceServiceIT {

    private static final double LAT = 24.7136;
    private static final double LON = 46.6753;
    private static final Instant BASE = Instant.parse("2026-12-29T10:00:00Z");
    private static final MutableClock CLOCK = new MutableClock(BASE);

    private static final String LULU_JSON = """
        {"elements":[{"type":"node","id":9001,"lat":24.7136,"lon":46.6753,\
        "tags":{"name":"LuLu","website":"https://www.luluhypermarket.com/sa/en","shop":"supermarket"}}]}
        """;

    private static final AtomicInteger REQUESTS = new AtomicInteger();
    private static final AtomicReference<HttpHandler> HANDLER = new AtomicReference<>();
    private static HttpServer server;
    private static ExecutorService serverExecutor;

    @TestConfiguration
    static class ClockConfig {

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }

    @DynamicPropertySource
    static void overpassProperties(DynamicPropertyRegistry registry) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverExecutor = Executors.newCachedThreadPool();
        server.setExecutor(serverExecutor);
        server.createContext("/", exchange -> {
            REQUESTS.incrementAndGet();
            HttpHandler handler = HANDLER.get();
            try {
                if (handler == null) {
                    respond(exchange, 200, LULU_JSON, null);
                } else {
                    handler.handle(exchange);
                }
            } catch (RuntimeException e) {
                respond(exchange, 500, "handler failure", null);
            }
        });
        server.start();
        registry.add("mfg.nearby.overpass.url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
        if (serverExecutor != null) {
            serverExecutor.shutdownNow();
        }
    }

    @Autowired
    OverpassPlaceService service;

    @Autowired
    OverpassClient overpassClient;

    @Autowired
    NearbyBusinessRepository repository;

    @Autowired
    OverpassRateLimiter rateLimiter;

    @Autowired
    OverpassCircuitBreaker circuitBreaker;

    @Autowired
    BrandRepository brandRepository;

    @Autowired
    MeterRegistry meterRegistry;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    NearbyProperties nearbyProperties;

    @BeforeEach
    void setUp() {
        // Move forward between tests so provider state (retry-after defer, rolling hour, failure window) from an
        // earlier test is already in the past, while keeping the clock deterministic for assertions.
        CLOCK.advance(Duration.ofHours(1));
        REQUESTS.set(0);
        HANDLER.set(null);
        assertThat(nearbyProperties.overpass().enabled()).as("overpass enabled in IT").isTrue();
        assertThat(nearbyProperties.overpass().url()).as("overpass url in IT").startsWith("http://127.0.0.1:");
        cleaner.purgeAll().block();
        db.sql(
            "INSERT INTO brand_registry (brand_key, canonical_name_en, category_code, active) " +
                "VALUES ('lulu', 'LuLu', 'food_drink.grocery', true)"
        )
            .then()
            .block();
        db.sql(
            "INSERT INTO brand_alias (brand_key, alias_norm, locale, match_type, priority) " +
                "VALUES ('lulu', 'lulu', 'en', 'exact', 1)"
        )
            .then()
            .block();
    }

    @AfterEach
    void tearDown() {
        cleaner.purgeAll().block();
    }

    private static void respond(HttpExchange exchange, int status, String body, String retryAfter) {
        try {
            exchange.getRequestBody().readAllBytes();
        } catch (IOException ignored) {
            // request body may already be consumed
        }
        if (retryAfter != null) {
            exchange.getResponseHeaders().add("Retry-After", retryAfter);
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        try {
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        } catch (IOException ignored) {
            // client may have given up on the exchange
        }
    }

    @Test
    void fresh_cache_serves_second_lookup_without_another_provider_request() {
        double hitsBefore = meterRegistry.get("mfg.overpass.cache.hit").counter().count();
        double missesBefore = meterRegistry.get("mfg.overpass.cache.miss").counter().count();

        List<BusinessPlace> first = service.findPlaces(LAT, LON, 3_000).block();
        List<BusinessPlace> second = service.findPlaces(LAT, LON, 3_000).block();

        assertThat(REQUESTS.get()).isEqualTo(1);
        assertThat(first).hasSize(1);
        assertThat(second).hasSize(1);
        BusinessPlace place = second.get(0);
        assertThat(place.osmType()).isEqualTo("N");
        assertThat(place.osmId()).isEqualTo(9001L);
        assertThat(place.nameEn()).isEqualTo("LuLu");
        assertThat(place.normalizedName()).isEqualTo("lulu");
        assertThat(place.brandKey()).isEqualTo("lulu");
        assertThat(place.categoryCode()).isEqualTo("food_drink.grocery");
        assertThat(place.websiteHost()).isEqualTo("luluhypermarket.com");
        assertThat(place.source()).isEqualTo("OSM");
        assertThat(meterRegistry.get("mfg.overpass.cache.hit").counter().count() - hitsBefore).isEqualTo(1.0);
        assertThat(meterRegistry.get("mfg.overpass.cache.miss").counter().count() - missesBefore).isEqualTo(1.0);
        assertThat(meterRegistry.get("mfg.overpass.request.duration").timer().count()).isGreaterThanOrEqualTo(1L);
        assertThat(meterRegistry.get("mfg.overpass.circuit.state").gauge().value()).isEqualTo(0.0);
    }

    @Test
    void provider_failure_serves_stale_cached_places_and_never_fails() {
        List<BusinessPlace> first = service.findPlaces(LAT, LON, 3_000).block();
        assertThat(first).hasSize(1);
        assertThat(REQUESTS.get()).isEqualTo(1);

        db.sql("UPDATE nearby_grid_cell SET status = 'STALE', expires_at = :past WHERE provider = 'OSM'")
            .bind("past", LocalDateTime.ofInstant(CLOCK.instant().minusSeconds(60), ZoneOffset.UTC))
            .then()
            .block();
        HANDLER.set(exchange -> respond(exchange, 504, "gateway timeout", null));

        List<BusinessPlace> degraded = service.findPlaces(LAT, LON, 3_000).block();

        assertThat(degraded).isNotNull().hasSize(1);
        assertThat(degraded.get(0).osmId()).isEqualTo(9001L);
        assertThat(REQUESTS.get()).isEqualTo(2);
        List<NearbyGridCell> cells = repository
            .findCells("OSM", NearbyGrid.cellsFor(GeoBox.around(LAT, LON, 3_000)))
            .collectList()
            .block();
        assertThat(cells).isNotEmpty();
        assertThat(cells).allSatisfy(cell -> {
            assertThat(cell.status()).isEqualTo("ERROR");
            assertThat(cell.lastErrorCode()).isEqualTo("http_504");
        });
    }

    @Test
    void provider_429_respects_retry_after_and_degrades() {
        AtomicInteger calls = new AtomicInteger();
        HANDLER.set(exchange -> {
            if (calls.incrementAndGet() == 1) {
                respond(exchange, 429, "too many requests", "2");
            } else {
                respond(exchange, 200, LULU_JSON, null);
            }
        });

        List<BusinessPlace> first = service.findPlaces(LAT, LON, 3_000).block();
        assertThat(first).isNotNull().isEmpty();
        assertThat(REQUESTS.get()).isEqualTo(1);

        List<BusinessPlace> deferred = service.findPlaces(LAT, LON, 3_000).block();
        assertThat(deferred).isNotNull().isEmpty();
        assertThat(REQUESTS.get()).isEqualTo(1);
        List<NearbyGridCell> cells = repository
            .findCells("OSM", NearbyGrid.cellsFor(GeoBox.around(LAT, LON, 3_000)))
            .collectList()
            .block();
        assertThat(cells).isNotEmpty();
        assertThat(cells).allSatisfy(cell -> {
            assertThat(cell.status()).isEqualTo("ERROR");
            assertThat(cell.lastErrorCode()).isEqualTo("rate_limited");
        });

        CLOCK.advance(Duration.ofSeconds(2));

        List<BusinessPlace> recovered = service.findPlaces(LAT, LON, 3_000).block();
        assertThat(recovered).isNotNull().hasSize(1);
        assertThat(recovered.get(0).osmId()).isEqualTo(9001L);
        assertThat(REQUESTS.get()).isEqualTo(2);
    }

    @Test
    void concurrent_identical_lookups_issue_one_provider_request() {
        HANDLER.set(exchange -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, LULU_JSON, null);
        });

        Tuple2<List<BusinessPlace>, List<BusinessPlace>> both = Mono.zip(
            service.findPlaces(LAT, LON, 3_000),
            service.findPlaces(LAT, LON, 3_000)
        )
            .block(Duration.ofSeconds(10));

        assertThat(both).isNotNull();
        assertThat(REQUESTS.get()).isEqualTo(1);
        assertThat(both.getT1()).hasSize(1);
        assertThat(both.getT2()).hasSize(1);
        assertThat(both.getT1().get(0).osmId()).isEqualTo(both.getT2().get(0).osmId());
    }

    @Test
    void provider_disabled_returns_empty_places_and_no_network() {
        REQUESTS.set(0);
        NearbyProperties disabled = new NearbyProperties(
            15000,
            new NearbyProperties.OverpassProperties(
                false,
                "http://127.0.0.1:" + server.getAddress().getPort(),
                24,
                7,
                4000,
                1,
                0L,
                120
            )
        );
        OverpassPlaceService disabledService = new OverpassPlaceService(
            overpassClient,
            repository,
            rateLimiter,
            circuitBreaker,
            brandRepository,
            disabled,
            new SimpleMeterRegistry(),
            CLOCK
        );

        List<BusinessPlace> places = disabledService.findPlaces(LAT, LON, 3_000).block();

        assertThat(places).isNotNull().isEmpty();
        assertThat(REQUESTS.get()).isZero();
    }
}
