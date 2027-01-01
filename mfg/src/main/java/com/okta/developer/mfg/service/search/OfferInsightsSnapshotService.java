package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.OfferInsightsRepository;
import com.okta.developer.mfg.repository.OfferInsightsSnapshotRepository;
import com.okta.developer.mfg.repository.OfferInsightsSnapshotRepository.SnapshotRow;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

/**
 * Precomputed insights read model (CQRS snapshot). {@link #refresh()} recomputes the global and per-country insights
 * responses with the same aggregate and mapping as the live path, serializes them as JSON and stores each row tagged
 * with the current {@link Clock} instant under scope key {@code ALL} or {@code COUNTRY:<CC>}. {@link #read(String)}
 * serves a stored response only while it is younger than {@link #MAX_AGE}; a missing, stale or unparseable row is a
 * miss so the caller falls back to the live aggregate path, and read errors are logged and never propagate.
 */
@Service
public class OfferInsightsSnapshotService {

    private static final Logger LOG = LoggerFactory.getLogger(OfferInsightsSnapshotService.class);

    static final String SCOPE_KEY_ALL = "ALL";
    static final String COUNTRY_KEY_PREFIX = "COUNTRY:";
    static final Duration MAX_AGE = Duration.ofMinutes(15);

    private final OfferInsightsSnapshotRepository snapshots;
    private final OfferInsightsRepository insights;
    private final OfferLifecycleProperties lifecycle;
    private final MfgFeatureProperties features;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OfferInsightsSnapshotService(
        OfferInsightsSnapshotRepository snapshots,
        OfferInsightsRepository insights,
        OfferLifecycleProperties lifecycle,
        MfgFeatureProperties features,
        ObjectMapper objectMapper,
        Clock clock
    ) {
        this.snapshots = snapshots;
        this.insights = insights;
        this.lifecycle = lifecycle;
        this.features = features;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    static String scopeKey(String normalizedCountryOrNull) {
        if (normalizedCountryOrNull == null) {
            return SCOPE_KEY_ALL;
        }
        return COUNTRY_KEY_PREFIX + normalizedCountryOrNull.trim().toUpperCase(Locale.ROOT);
    }

    /** Recomputes and stores the global snapshot plus one snapshot per active-offer country. */
    public Mono<Void> refresh() {
        return refreshScope(null)
            .thenMany(
                snapshots
                    .findActiveCountryCodes(lifecycle.freshnessTtlDays())
                    .flatMapMany(Flux::fromIterable)
                    .concatMap(this::refreshScope)
            )
            .then();
    }

    private Mono<Void> refreshScope(String countryOrNull) {
        String scopeKey = scopeKey(countryOrNull);
        return insights
            .aggregate(countryOrNull, lifecycle.freshnessTtlDays())
            .flatMap(aggregate -> {
                OfferInsightsResponse response = OfferInsightsResponseMapper.toResponse(
                    aggregate,
                    features.taxonomyEnabled(),
                    clock
                );
                String payload = serialize(scopeKey, response);
                if (payload == null) {
                    return Mono.empty();
                }
                return snapshots.upsert(scopeKey, payload, clock.instant());
            })
            .then();
    }

    private String serialize(String scopeKey, OfferInsightsResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (Exception error) {
            LOG.warn("offer insights snapshot: could not serialize scope {}", scopeKey, error);
            return null;
        }
    }

    /**
     * Returns the stored snapshot for the normalized country code (or the global one when {@code null}) when it is
     * younger than {@link #MAX_AGE}; otherwise (missing, stale, corrupt or read error) returns {@code Mono.empty()}.
     */
    public Mono<OfferInsightsResponse> read(String normalizedCountryOrNull) {
        String scopeKey = scopeKey(normalizedCountryOrNull);
        return snapshots
            .findByScopeKey(scopeKey)
            .flatMap(row -> parseFresh(scopeKey, row))
            .onErrorResume(error -> {
                LOG.warn("offer insights snapshot: read failed for scope {}", scopeKey, error);
                return Mono.empty();
            });
    }

    private Mono<OfferInsightsResponse> parseFresh(String scopeKey, SnapshotRow row) {
        Instant cutoff = clock.instant().minus(MAX_AGE);
        if (row.generatedAt() == null || !row.generatedAt().isAfter(cutoff)) {
            return Mono.empty();
        }
        try {
            OfferInsightsResponse response = objectMapper.readValue(row.payload(), OfferInsightsResponse.class);
            return response == null ? Mono.empty() : Mono.just(response);
        } catch (Exception error) {
            LOG.warn("offer insights snapshot: could not parse scope {}", scopeKey, error);
            return Mono.empty();
        }
    }
}
