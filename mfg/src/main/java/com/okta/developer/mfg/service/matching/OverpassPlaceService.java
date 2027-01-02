package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.BrandAliasRow;
import com.okta.developer.mfg.repository.BrandRepository;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.GeoBox;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import com.okta.developer.mfg.repository.NearbyGridCell;
import com.okta.developer.mfg.repository.OsmPlaceRow;
import com.okta.developer.mfg.util.BrandNormalizer;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.Disposable;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;
import reactor.core.publisher.Sinks;

/**
 * Overpass-backed nearby place lookup with a 0.05 degree grid cache, single-flight per snapped bounding box and
 * graceful degradation. Fresh cache rows are served without touching the provider; stale rows stay usable for the
 * configured retention window when the provider is disabled, circuit-open, rate-limited or failing. Failures never
 * propagate to the caller: the lookup completes with whatever cached places are available, or an empty list.
 *
 * <p>Raw user coordinates are never logged or persisted; logs carry the provider and coarse grid indices only.
 */
@Service
public class OverpassPlaceService {

    static final String PROVIDER = "OSM";
    private static final String STATUS_FRESH = "FRESH";
    private static final String STATUS_ERROR = "ERROR";
    private static final Logger LOG = LoggerFactory.getLogger(OverpassPlaceService.class);

    private final OverpassClient client;
    private final NearbyBusinessRepository repository;
    private final OverpassRateLimiter limiter;
    private final OverpassCircuitBreaker breaker;
    private final BrandRepository brands;
    private final NearbyProperties properties;
    private final Clock clock;
    private final Counter cacheHits;
    private final Counter cacheMisses;
    private final Timer requestTimer;
    private final ConcurrentHashMap<String, InFlight> inFlight = new ConcurrentHashMap<>();

    public OverpassPlaceService(
        OverpassClient client,
        NearbyBusinessRepository repository,
        OverpassRateLimiter limiter,
        OverpassCircuitBreaker breaker,
        BrandRepository brands,
        NearbyProperties properties,
        MeterRegistry registry,
        Clock clock
    ) {
        this.client = client;
        this.repository = repository;
        this.limiter = limiter;
        this.breaker = breaker;
        this.brands = brands;
        this.properties = properties;
        this.clock = clock;
        this.cacheHits = Counter.builder("mfg.overpass.cache.hit").register(registry);
        this.cacheMisses = Counter.builder("mfg.overpass.cache.miss").register(registry);
        this.requestTimer = Timer.builder("mfg.overpass.request.duration").register(registry);
        Gauge.builder("mfg.overpass.circuit.state", breaker, OverpassCircuitBreaker::stateCode).register(registry);
    }

    /**
     * Returns cached or freshly fetched Overpass places around the supplied point. Always completes with a list; a
     * provider or persistence failure yields the usable cache or an empty list.
     */
    public Mono<List<BusinessPlace>> findPlaces(double latitude, double longitude, int radiusMetres) {
        return Mono.defer(() -> {
            GeoBox rawBox = GeoBox.around(latitude, longitude, radiusMetres);
            NearbyGrid.GridCell min = NearbyGrid.cellFor(rawBox.minLat(), rawBox.minLon());
            NearbyGrid.GridCell max = NearbyGrid.cellFor(rawBox.maxLat(), rawBox.maxLon());
            List<NearbyGrid.GridCell> cells = NearbyGrid.cellsFor(rawBox);
            GeoBox box = new GeoBox(
                min.gridY() * NearbyGrid.CELL_DEGREES,
                (max.gridY() + 1) * NearbyGrid.CELL_DEGREES,
                min.gridX() * NearbyGrid.CELL_DEGREES,
                (max.gridX() + 1) * NearbyGrid.CELL_DEGREES
            );
            Instant now = clock.instant();
            return repository
                .findCells(PROVIDER, cells)
                .collectList()
                .flatMap(rows -> {
                    if (allFresh(cells, rows, now)) {
                        cacheHits.increment();
                        return loadPlaces(box, clock.instant());
                    }
                    cacheMisses.increment();
                    if (!properties.overpass().enabled()) {
                        return loadPlaces(box, clock.instant());
                    }
                    return fetchShared(box, cells, now);
                })
                .onErrorResume(error -> Mono.just(List.of()));
        });
    }

    private Mono<List<BusinessPlace>> fetchShared(GeoBox box, List<NearbyGrid.GridCell> cells, Instant now) {
        String key = boxKey(box);
        return Mono.defer(() -> {
            InFlight flight = inFlight.computeIfAbsent(key, k -> new InFlight(k, inFlight));
            return flight
                .join(performFetch(box, cells, now))
                .then(Mono.defer(() -> loadPlaces(box, clock.instant())))
                .onErrorResume(error -> loadPlaces(box, clock.instant()));
        });
    }

    private Mono<List<OsmPlaceRow>> performFetch(GeoBox box, List<NearbyGrid.GridCell> cells, Instant now) {
        return Mono.defer(() -> {
            if (!breaker.allowRequest()) {
                return failCells(cells, now, "circuit_open")
                    .then(Mono.error(new IllegalStateException("Overpass circuit is open")));
            }
            // usingWhen cleans the permit up on complete, error and cancellation, including a cancel that lands
            // between the permit emission and the fetch subscription. Permit.release() is idempotent.
            return Mono.usingWhen(
                limiter.acquire(),
                permit -> fetchWithPermit(box, cells, now),
                permit -> {
                    permit.release();
                    return Mono.empty();
                }
            )
                .onErrorResume(OverpassBusyException.class, busy -> {
                    breaker.abandonProbe();
                    return failCells(cells, now, "rate_limited").then(Mono.error(busy));
                })
                .doFinally(signal -> {
                    if (signal == SignalType.CANCEL) {
                        breaker.abandonProbe();
                    }
                });
        });
    }

    private Mono<List<OsmPlaceRow>> fetchWithPermit(GeoBox box, List<NearbyGrid.GridCell> cells, Instant now) {
        return Mono.defer(() -> {
            Timer.Sample sample = Timer.start();
            return client
                .fetch(box)
                .doFinally(signal -> sample.stop(requestTimer))
                .onErrorResume(error -> handleFetchError(error, cells, now))
                .flatMap(rows -> {
                    breaker.recordSuccess();
                    return storeFetchedPlaces(rows, cells, now);
                });
        });
    }

    private Mono<List<OsmPlaceRow>> handleFetchError(Throwable error, List<NearbyGrid.GridCell> cells, Instant now) {
        breaker.recordFailure();
        if (error instanceof OverpassClient.OverpassException overpass && overpass.retryAfterMillis() != null) {
            limiter.deferUntil(now.plusMillis(overpass.retryAfterMillis()));
        }
        String errorCode = errorCode(error);
        logFailure(errorCode, cells, error);
        return failCells(cells, now, errorCode).then(Mono.error(error));
    }

    private Mono<List<OsmPlaceRow>> storeFetchedPlaces(List<OsmPlaceRow> rows, List<NearbyGrid.GridCell> cells, Instant now) {
        NearbyProperties.OverpassProperties overpass = properties.overpass();
        Instant placeExpires = now.plus(Duration.ofDays(overpass.staleRetentionDays()));
        Instant cellExpires = now.plus(Duration.ofHours(overpass.cacheTtlHours()));
        return brands
            .findAllAliases()
            .collectList()
            .map(aliases -> toBusinessPlaces(rows, aliases))
            .flatMap(places ->
                repository
                    .upsertOsmPlaces(places, now, now, placeExpires)
                    .then(repository.upsertCells(PROVIDER, cells, STATUS_FRESH, now, cellExpires, places.size(), null))
                    .thenReturn(rows)
            );
    }

    private Mono<Void> failCells(List<NearbyGrid.GridCell> cells, Instant now, String errorCode) {
        return repository
            .upsertCells(PROVIDER, cells, STATUS_ERROR, now, now, 0, errorCode)
            .onErrorResume(error -> Mono.empty());
    }

    private Mono<List<BusinessPlace>> loadPlaces(GeoBox box, Instant now) {
        return repository.findOsmPlacesInBox(box, now).collectList();
    }

    private static boolean allFresh(List<NearbyGrid.GridCell> cells, List<NearbyGridCell> rows, Instant now) {
        Map<String, NearbyGridCell> byCell = new HashMap<>();
        for (NearbyGridCell row : rows) {
            byCell.put(row.gridX() + ":" + row.gridY(), row);
        }
        for (NearbyGrid.GridCell cell : cells) {
            NearbyGridCell row = byCell.get(cell.gridX() + ":" + cell.gridY());
            if (row == null) {
                return false;
            }
            if (!STATUS_FRESH.equals(row.status())) {
                return false;
            }
            if (row.expiresAt() == null || !row.expiresAt().isAfter(now)) {
                return false;
            }
        }
        return true;
    }

    private static List<BusinessPlace> toBusinessPlaces(List<OsmPlaceRow> rows, List<BrandAliasRow> aliases) {
        Map<String, String> brandByAlias = new HashMap<>();
        for (BrandAliasRow alias : aliases) {
            if (alias.aliasNorm() == null || alias.brandKey() == null) {
                continue;
            }
            brandByAlias.putIfAbsent(alias.aliasNorm(), alias.brandKey());
        }
        List<BusinessPlace> places = new ArrayList<>(rows.size());
        for (OsmPlaceRow row : rows) {
            String normalizedName = BrandNormalizer.normalize(row.name());
            String brandKey = normalizedName.isEmpty() ? null : brandByAlias.get(normalizedName);
            String websiteHost = BrandNormalizer.websiteHost(row.website());
            places.add(
                new BusinessPlace(
                    null,
                    null,
                    row.osmType(),
                    row.osmId(),
                    row.name(),
                    null,
                    normalizedName,
                    brandKey,
                    row.categoryCode(),
                    websiteHost.isEmpty() ? null : websiteHost,
                    row.addressText(),
                    null,
                    row.latitude(),
                    row.longitude(),
                    PROVIDER,
                    null
                )
            );
        }
        return places;
    }

    private static String errorCode(Throwable error) {
        if (error instanceof OverpassClient.OverpassException overpass) {
            return overpass.statusCode() > 0 ? "http_" + overpass.statusCode() : "timeout";
        }
        if (error instanceof OverpassResponseException) {
            return "invalid_response";
        }
        return "error";
    }

    private static void logFailure(String errorCode, List<NearbyGrid.GridCell> cells, Throwable error) {
        if (cells.isEmpty()) {
            LOG.warn(
                "Overpass nearby fetch failed provider={} errorCode={} error={}",
                PROVIDER,
                errorCode,
                error.getClass().getSimpleName()
            );
            return;
        }
        NearbyGrid.GridCell first = cells.get(0);
        NearbyGrid.GridCell last = cells.get(cells.size() - 1);
        LOG.warn(
            "Overpass nearby fetch failed provider={} gridX={}..{} gridY={}..{} errorCode={} error={}",
            PROVIDER,
            first.gridX(),
            last.gridX(),
            first.gridY(),
            last.gridY(),
            errorCode,
            error.getClass().getSimpleName()
        );
    }

    private static String boxKey(GeoBox box) {
        return String.format(Locale.ROOT, "%.4f:%.4f:%.4f:%.4f", box.minLat(), box.minLon(), box.maxLat(), box.maxLon());
    }

    /**
     * One in-flight provider fetch shared by concurrent callers for the same snapped box. Unlike {@code Mono.cache()},
     * the upstream fetch is cancelled when every joined subscriber cancels, so a cancelled half-open probe releases
     * both the circuit-breaker probe slot and the rate-limiter permit instead of leaving them wedged.
     *
     * <p>A cancelled flight is removed from the registry before the upstream is disposed and its sink is completed
     * with an empty list, so any caller that already holds the flight completes promptly instead of waiting on a
     * sink that can never receive a provider signal. The upstream fetch is started in {@link #join} (outside the
     * registry's compute lock) rather than in the registry mapping function.
     */
    static final class InFlight {

        private final String key;
        private final ConcurrentHashMap<String, InFlight> registry;
        private final Sinks.One<List<OsmPlaceRow>> sink = Sinks.one();
        private final AtomicInteger activeSubscribers = new AtomicInteger();
        private final AtomicBoolean started = new AtomicBoolean();
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private volatile Disposable upstream;

        InFlight(String key, ConcurrentHashMap<String, InFlight> registry) {
            this.key = key;
            this.registry = registry;
        }

        Mono<List<OsmPlaceRow>> join(Mono<List<OsmPlaceRow>> source) {
            return Mono.defer(() -> {
                if (cancelled.get()) {
                    return Mono.just(List.of());
                }
                activeSubscribers.incrementAndGet();
                startIfNeeded(source);
                if (cancelled.get()) {
                    activeSubscribers.decrementAndGet();
                    return Mono.just(List.of());
                }
                return sink
                    .asMono()
                    .doFinally(signal -> {
                        if (activeSubscribers.decrementAndGet() == 0) {
                            registry.remove(key, this);
                            if (signal == SignalType.CANCEL) {
                                cancelled.set(true);
                                Disposable current = upstream;
                                if (current != null) {
                                    current.dispose();
                                }
                                sink.tryEmitValue(List.of());
                            }
                        }
                    });
            });
        }

        private void startIfNeeded(Mono<List<OsmPlaceRow>> source) {
            if (!started.compareAndSet(false, true)) {
                return;
            }
            if (cancelled.get()) {
                sink.tryEmitValue(List.of());
                return;
            }
            Disposable subscription = source.subscribe(
                rows -> sink.tryEmitValue(rows),
                error -> sink.tryEmitError(error),
                () -> sink.tryEmitValue(List.of())
            );
            upstream = subscription;
            if (cancelled.get()) {
                subscription.dispose();
            }
        }
    }
}
