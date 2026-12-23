package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class IdentityRepositoryIT {

    private static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-22T09:05:00Z");
    private static final String HASH = "a".repeat(64);

    @Autowired
    IdentityRepository identity;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void purge_before() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge_after() {
        cleaner.purgeAll().block();
    }

    @Test
    void insert_and_find_returns_an_active_key() {
        identity.insert(HASH, NOW).block();

        IdentityRepository.AnonymousKeyState state = identity.findByHash(HASH).block();
        assertThat(state).isNotNull();
        assertThat(state.keyHash()).isEqualTo(HASH);
        assertThat(state.status()).isEqualTo("ACTIVE");
        assertThat(state.mergedToUserKey()).isNull();
        assertThat(state.tombstonedAt()).isNull();
    }

    @Test
    void duplicate_key_hash_is_rejected() {
        identity.insert(HASH, NOW).block();

        assertThatThrownBy(() -> identity.insert(HASH, LATER).block()).isInstanceOf(RuntimeException.class);
        Long rows = db
            .sql("SELECT count(*) FROM anonymous_key WHERE key_hash = :hash")
            .bind("hash", HASH)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(rows).isEqualTo(1L);
    }

    @Test
    void tombstone_if_active_only_updates_once() {
        identity.insert(HASH, NOW).block();

        Boolean first = identity.tombstoneIfActive(HASH, "sub-1", LATER).block();
        Boolean second = identity.tombstoneIfActive(HASH, "sub-2", LATER).block();

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        IdentityRepository.AnonymousKeyState state = identity.findByHash(HASH).block();
        assertThat(state).isNotNull();
        assertThat(state.status()).isEqualTo("TOMBSTONED");
        assertThat(state.mergedToUserKey()).isEqualTo("sub-1");
        assertThat(state.tombstonedAt()).isEqualTo(LATER);
    }

    @Test
    void tombstone_if_active_returns_false_for_unknown_hash() {
        assertThat(identity.tombstoneIfActive("b".repeat(64), "sub-1", LATER).block()).isFalse();
    }

    @Test
    void touch_updates_last_seen_at() {
        identity.insert(HASH, NOW).block();
        identity.touch(HASH, LATER).block();

        LocalDateTime lastSeen = db
            .sql("SELECT last_seen_at FROM anonymous_key WHERE key_hash = :hash")
            .bind("hash", HASH)
            .map((row, metadata) -> row.get(0, LocalDateTime.class))
            .one()
            .block();
        assertThat(lastSeen).isEqualTo(LocalDateTime.ofInstant(LATER, ZoneOffset.UTC));
    }

    @Test
    void usage_event_accepts_user_key() {
        db
            .sql(
                "INSERT INTO usage_event (feature, cost_units, occurred_at, user_key) " +
                    "VALUES (:feature, :costUnits, :occurredAt, :userKey)"
            )
            .bind("feature", "map_session")
            .bind("costUnits", 1)
            .bind("occurredAt", LocalDateTime.ofInstant(NOW, ZoneOffset.UTC))
            .bind("userKey", "anon:test")
            .fetch()
            .rowsUpdated()
            .block();

        String userKey = db
            .sql("SELECT user_key FROM usage_event WHERE feature = 'map_session'")
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
        assertThat(userKey).isEqualTo("anon:test");
    }

    @Test
    void schema_contains_expected_indexes_and_unique_constraints() {
        List<String> expectedIndexes = List.of(
            "ix_commitment__user_key",
            "ix_budget_envelope__user_key",
            "ix_user_card__user_key",
            "ix_preference_signal__user_key",
            "ix_usage_event__user_key",
            "ix_commitment_item__commitment_id",
            "ix_savings_event__user_key_occurred_at"
        );
        List<String> indexes = db
            .sql(
                "SELECT indexname FROM pg_indexes WHERE schemaname = current_schema() AND indexname IN (" +
                    "'ix_commitment__user_key', 'ix_budget_envelope__user_key', 'ix_user_card__user_key', " +
                    "'ix_preference_signal__user_key', 'ix_usage_event__user_key', 'ix_commitment_item__commitment_id', " +
                    "'ix_savings_event__user_key_occurred_at')"
            )
            .map((row, metadata) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        assertThat(indexes).containsExactlyInAnyOrderElementsOf(expectedIndexes);

        List<String> constraints = db
            .sql(
                "SELECT constraint_name FROM information_schema.table_constraints " +
                    "WHERE table_schema = current_schema() AND constraint_type = 'UNIQUE' " +
                    "AND constraint_name IN ('ux_anonymous_key__key_hash', 'ux_savings_event__commitment_item_id')"
            )
            .map((row, metadata) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        assertThat(constraints).containsExactlyInAnyOrder("ux_anonymous_key__key_hash", "ux_savings_event__commitment_item_id");
    }
}
