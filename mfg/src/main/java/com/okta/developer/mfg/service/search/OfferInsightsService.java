package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.FacetEntry;
import com.okta.developer.mfg.repository.OfferInsightsAggregate;
import com.okta.developer.mfg.repository.OfferInsightsRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Serves the global offer insights response: validates the optional country code, returns 404 while the insights
 * feature flag is off, caches the aggregate for 60 seconds per key (global or country code) using the injected
 * {@link Clock}, and records the repository call duration under {@code mfg.offer.insights.duration}. When the taxonomy
 * feature flag is off the response carries empty category and offer-type lists.
 */
@Service
public class OfferInsightsService {

    static final String SCOPE_ALL_ACTIVE = "ALL_ACTIVE";
    static final String DURATION_METRIC = "mfg.offer.insights.duration";

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);
    private static final String CACHE_KEY_ALL = "ALL";
    private static final String COUNTRY_CODE_ERROR = "countryCode must be a 2-letter ISO code";

    private final OfferInsightsRepository repository;
    private final OfferLifecycleProperties lifecycle;
    private final MfgFeatureProperties features;
    private final MeterRegistry registry;
    private final Clock clock;
    private final Map<String, CachedInsights> cache = new ConcurrentHashMap<>();
    private final Map<String, Mono<OfferInsightsResponse>> inFlight = new ConcurrentHashMap<>();

    public OfferInsightsService(
        OfferInsightsRepository repository,
        OfferLifecycleProperties lifecycle,
        MfgFeatureProperties features,
        MeterRegistry registry,
        Clock clock
    ) {
        this.repository = repository;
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
        String cacheKey = country == null ? CACHE_KEY_ALL : country;
        Instant now = clock.instant();
        CachedInsights cached = cache.get(cacheKey);
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return Mono.just(cached.response());
        }
        String requestedCountry = country;
        return Mono.defer(() -> {
            Instant checkNow = clock.instant();
            CachedInsights again = cache.get(cacheKey);
            if (again != null && checkNow.isBefore(again.expiresAt())) {
                return Mono.just(again.response());
            }
            return inFlight.computeIfAbsent(cacheKey, key -> loadAggregate(key, requestedCountry, checkNow));
        });
    }

    private Mono<OfferInsightsResponse> loadAggregate(String cacheKey, String country, Instant now) {
        Timer timer = Timer.builder(DURATION_METRIC).register(registry);
        Timer.Sample sample = Timer.start(registry);
        return repository
            .aggregate(country, lifecycle.freshnessTtlDays())
            .doFinally(signal -> sample.stop(timer))
            .map(this::toResponse)
            .doOnNext(response -> cache.put(cacheKey, new CachedInsights(response, now.plus(CACHE_TTL))))
            .doFinally(signal -> inFlight.remove(cacheKey))
            .cache();
    }

    private OfferInsightsResponse toResponse(OfferInsightsAggregate aggregate) {
        List<OfferInsightsResponse.BankInsight> banks =
            aggregate.banks() == null
                ? List.of()
                : aggregate
                      .banks()
                      .stream()
                      .map(row -> new OfferInsightsResponse.BankInsight(row.issuer(), row.offerCount(), row.cardCount()))
                      .toList();
        List<OfferInsightsResponse.StoreInsight> stores =
            aggregate.stores() == null
                ? List.of()
                : aggregate
                      .stores()
                      .stream()
                      .map(row ->
                          new OfferInsightsResponse.StoreInsight(
                              row.merchantId(),
                              row.merchantSlug(),
                              row.brandKey(),
                              row.nameEn(),
                              row.nameAr(),
                              row.offerCount()
                          )
                      )
                      .toList();
        boolean taxonomyEnabled = features.taxonomyEnabled();
        List<OfferInsightsResponse.TermInsight> categories = taxonomyEnabled ? toTerms(aggregate.categories()) : List.of();
        List<OfferInsightsResponse.TermInsight> offerTypes = taxonomyEnabled ? toTerms(aggregate.offerTypes()) : List.of();
        Instant asOf = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        return new OfferInsightsResponse(
            SCOPE_ALL_ACTIVE,
            asOf,
            aggregate.totalOffers(),
            stores.size(),
            banks.size(),
            banks,
            stores,
            categories,
            offerTypes
        );
    }

    private static List<OfferInsightsResponse.TermInsight> toTerms(List<FacetEntry> entries) {
        if (entries == null) {
            return List.of();
        }
        return entries
            .stream()
            .map(entry -> new OfferInsightsResponse.TermInsight(entry.code(), entry.count()))
            .toList();
    }

    private record CachedInsights(OfferInsightsResponse response, Instant expiresAt) {}
}
