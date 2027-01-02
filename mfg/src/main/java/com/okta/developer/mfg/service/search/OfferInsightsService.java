package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.OfferInsightsRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Serves the offer insights response: validates the optional country code, returns 404 while the insights feature
 * flag is off, serves a fresh precomputed snapshot when available and otherwise falls back to the live aggregate,
 * which is cached for 60 seconds per key (global or country code) using the injected {@link Clock} and records the
 * repository call duration under {@code mfg.offer.insights.duration}. Snapshot read failures never fail the request;
 * they are logged and treated as a miss.
 */
@Service
public class OfferInsightsService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferInsightsService.class);
    static final String SCOPE_ALL_ACTIVE = OfferInsightsResponseMapper.SCOPE_ALL_ACTIVE;
    static final String DURATION_METRIC = "mfg.offer.insights.duration";

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);
    private static final String CACHE_KEY_ALL = "ALL";
    private static final String COUNTRY_CODE_ERROR = "countryCode must be a 2-letter ISO code";

    private final OfferInsightsRepository repository;
    private final OfferInsightsSnapshotService snapshots;
    private final OfferLifecycleProperties lifecycle;
    private final MfgFeatureProperties features;
    private final MeterRegistry registry;
    private final Clock clock;
    private final Map<String, CachedInsights> cache = new ConcurrentHashMap<>();
    private final Map<String, Mono<OfferInsightsResponse>> inFlight = new ConcurrentHashMap<>();

    public OfferInsightsService(
        OfferInsightsRepository repository,
        OfferInsightsSnapshotService snapshots,
        OfferLifecycleProperties lifecycle,
        MfgFeatureProperties features,
        MeterRegistry registry,
        Clock clock
    ) {
        this.repository = repository;
        this.snapshots = snapshots;
        this.lifecycle = lifecycle;
        this.features = features;
        this.registry = registry;
        this.clock = clock;
    }

    public Mono<OfferInsightsResponse> insights(String countryCodeOrNull) {
        if (!features.insightsEnabled()) {
            return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Insights disabled"));
        }
        String country;
        if (countryCodeOrNull == null) {
            country = null;
        } else {
            String normalized = countryCodeOrNull.trim().toUpperCase(Locale.ROOT);
            if (!normalized.matches("[A-Z]{2}")) {
                return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, COUNTRY_CODE_ERROR));
            }
            country = normalized;
        }
        return Mono
            .defer(() -> snapshots.read(country))
            .onErrorResume(error -> {
                LOG.warn("offer insights: snapshot read failed; falling back to live aggregate", error);
                return Mono.empty();
            })
            .switchIfEmpty(Mono.defer(() -> cachedOrAggregate(country)));
    }

    private Mono<OfferInsightsResponse> cachedOrAggregate(String country) {
        String cacheKey = country == null ? CACHE_KEY_ALL : country;
        Instant now = clock.instant();
        CachedInsights cached = cache.get(cacheKey);
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return Mono.just(cached.response());
        }
        return Mono.defer(() -> {
            Instant checkNow = clock.instant();
            CachedInsights again = cache.get(cacheKey);
            if (again != null && checkNow.isBefore(again.expiresAt())) {
                return Mono.just(again.response());
            }
            return inFlight.computeIfAbsent(cacheKey, key -> loadAggregate(key, country, checkNow));
        });
    }

    private Mono<OfferInsightsResponse> loadAggregate(String cacheKey, String country, Instant now) {
        Timer timer = Timer.builder(DURATION_METRIC).register(registry);
        Timer.Sample sample = Timer.start(registry);
        return repository
            .aggregate(country, lifecycle.freshnessTtlDays())
            .doFinally(signal -> sample.stop(timer))
            .map(aggregate -> OfferInsightsResponseMapper.toResponse(aggregate, features.taxonomyEnabled(), clock))
            .doOnNext(response -> cache.put(cacheKey, new CachedInsights(response, now.plus(CACHE_TTL))))
            .doFinally(signal -> inFlight.remove(cacheKey))
            .cache();
    }

    private record CachedInsights(OfferInsightsResponse response, Instant expiresAt) {}
}
