package com.okta.developer.mfg.repository;

import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Moves rows from an anonymous {@code anon:<token>} user key to the signed-in subject's key. Only the five owned
 * tables are re-keyed here; {@code savings_event} is deliberately never touched by a merge, and
 * {@code commitment_item} follows its commitment through the {@code commitment_id} join.
 */
@Repository
public class MergeRepository {

    private final DatabaseClient db;

    public MergeRepository(DatabaseClient db) {
        this.db = db;
    }

    public Mono<Long> rekeyCommitments(String fromUserKey, String toUserKey) {
        return db
            .sql("UPDATE commitment SET user_key = :toUserKey WHERE user_key = :fromUserKey")
            .bind("fromUserKey", fromUserKey)
            .bind("toUserKey", toUserKey)
            .fetch()
            .rowsUpdated();
    }

    public Mono<Long> rekeyBudgetEnvelopes(String fromUserKey, String toUserKey) {
        return db
            .sql("UPDATE budget_envelope SET user_key = :toUserKey WHERE user_key = :fromUserKey")
            .bind("fromUserKey", fromUserKey)
            .bind("toUserKey", toUserKey)
            .fetch()
            .rowsUpdated();
    }

    public Mono<Long> rekeyUserCards(String fromUserKey, String toUserKey) {
        return db
            .sql("UPDATE user_card SET user_key = :toUserKey WHERE user_key = :fromUserKey")
            .bind("fromUserKey", fromUserKey)
            .bind("toUserKey", toUserKey)
            .fetch()
            .rowsUpdated();
    }

    public Mono<Long> rekeyPreferenceSignals(String fromUserKey, String toUserKey) {
        return db
            .sql("UPDATE preference_signal SET user_key = :toUserKey WHERE user_key = :fromUserKey")
            .bind("fromUserKey", fromUserKey)
            .bind("toUserKey", toUserKey)
            .fetch()
            .rowsUpdated();
    }

    public Mono<Long> rekeyUsageEvents(String fromUserKey, String toUserKey) {
        return db
            .sql("UPDATE usage_event SET user_key = :toUserKey WHERE user_key = :fromUserKey")
            .bind("fromUserKey", fromUserKey)
            .bind("toUserKey", toUserKey)
            .fetch()
            .rowsUpdated();
    }
}
