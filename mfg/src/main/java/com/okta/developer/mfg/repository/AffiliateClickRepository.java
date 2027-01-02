package com.okta.developer.mfg.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Append-only click log for outbound offer redirects. The session hash is anonymised and no raw IP, user agent,
 * email or other personal identifier is stored. Timestamps are naive UTC wall clocks.
 */
@Repository
public class AffiliateClickRepository {

    private final DatabaseClient db;

    public AffiliateClickRepository(DatabaseClient db) {
        this.db = db;
    }

    public Mono<Void> record(
        long offerId,
        String offerKey,
        String merchant,
        String program,
        String sessionHash,
        Instant clickedAt
    ) {
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(
                "INSERT INTO affiliate_click (offer_id, offer_key, merchant, program, session_hash, clicked_at) " +
                    "VALUES (:offerId, :offerKey, :merchant, :program, :sessionHash, :clickedAt)"
            )
            .bind("offerId", offerId)
            .bind("offerKey", offerKey)
            .bind("clickedAt", LocalDateTime.ofInstant(clickedAt, ZoneOffset.UTC));
        spec = merchant == null ? spec.bindNull("merchant", String.class) : spec.bind("merchant", merchant);
        spec = program == null ? spec.bindNull("program", String.class) : spec.bind("program", program);
        spec = sessionHash == null ? spec.bindNull("sessionHash", String.class) : spec.bind("sessionHash", sessionHash);
        return spec.fetch().rowsUpdated().then();
    }
}
