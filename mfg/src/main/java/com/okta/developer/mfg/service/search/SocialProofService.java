package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.IdentityProperties;
import org.springframework.http.HttpStatus;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Aggregate social proof for a public offer: distinct savers within the configured window, exposed only once the
 * configured k-threshold is reached. Counts below the threshold are never returned.
 */
@Service
public class SocialProofService {

    private static final String OFFER_SOURCE_TIER_SQL = "SELECT source_tier FROM offer WHERE id = :offerId";

    private static final String DISTINCT_SAVERS_SQL =
        "SELECT COUNT(DISTINCT se.user_key) AS distinct_savers FROM savings_event se " +
        "WHERE se.offer_id = :offerId " +
        "AND se.occurred_at >= (now() AT TIME ZONE 'UTC') - make_interval(days => :windowDays)";

    private final DatabaseClient db;
    private final IdentityProperties identityProperties;

    public SocialProofService(DatabaseClient db, IdentityProperties identityProperties) {
        this.db = db;
        this.identityProperties = identityProperties;
    }

    public Mono<SocialProofView> socialProof(Long offerId) {
        int threshold = identityProperties.socialProofThreshold();
        int windowDays = identityProperties.socialProofWindowDays();
        return db
            .sql(OFFER_SOURCE_TIER_SQL)
            .bind("offerId", offerId)
            .map((row, metadata) -> row.get("source_tier", String.class))
            .one()
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found")))
            .flatMap(sourceTier ->
                db
                    .sql(DISTINCT_SAVERS_SQL)
                    .bind("offerId", offerId)
                    .bind("windowDays", windowDays)
                    .map((row, metadata) -> row.get("distinct_savers", Long.class))
                    .one()
                    .defaultIfEmpty(0L)
                    .map(distinctSavers -> toView(offerId, sourceTier, distinctSavers, threshold))
            );
    }

    private static SocialProofView toView(Long offerId, String sourceTier, Long distinctSavers, int threshold) {
        boolean visible = distinctSavers != null && distinctSavers >= threshold;
        return new SocialProofView(
            offerId,
            visible ? distinctSavers : null,
            threshold,
            visible,
            "SEED".equals(sourceTier)
        );
    }
}
