package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class OfferLifecyclePropertiesTest {

    private static final Duration SOURCE_TIMEOUT = Duration.ofMinutes(2);
    private static final Duration STALE_RUN_THRESHOLD = Duration.ofMinutes(10);
    private static final Duration BACKFILL_TIMEOUT = Duration.ofMinutes(2);

    private static OfferLifecycleProperties valid(
        boolean enabled,
        String cron,
        String dropDirectory,
        int freshnessTtlDays,
        int maxAttempts,
        Duration retryBackoff
    ) {
        return new OfferLifecycleProperties(
            enabled,
            cron,
            dropDirectory,
            freshnessTtlDays,
            maxAttempts,
            retryBackoff,
            SOURCE_TIMEOUT,
            STALE_RUN_THRESHOLD,
            200,
            BACKFILL_TIMEOUT
        );
    }

    @Test
    void defaults_are_valid_and_preserved() {
        OfferLifecycleProperties properties = new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            "incoming",
            7,
            3,
            Duration.ofSeconds(30),
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            200,
            Duration.ofMinutes(2)
        );

        assertThat(properties.enabled()).isTrue();
        assertThat(properties.cron()).isEqualTo("0 0 * * * *");
        assertThat(properties.dropDirectory()).isEqualTo("incoming");
        assertThat(properties.freshnessTtlDays()).isEqualTo(7);
        assertThat(properties.maxAttempts()).isEqualTo(3);
        assertThat(properties.retryBackoff()).isEqualTo(Duration.ofSeconds(30));
        assertThat(properties.sourceTimeout()).isEqualTo(Duration.ofMinutes(2));
        assertThat(properties.staleRunThreshold()).isEqualTo(Duration.ofMinutes(10));
        assertThat(properties.backfillMaxBatches()).isEqualTo(200);
        assertThat(properties.backfillTimeout()).isEqualTo(Duration.ofMinutes(2));
    }

    @Test
    void freshness_ttl_days_must_be_at_least_one() {
        assertThatThrownBy(() -> valid(true, "0 0 * * * *", "", 0, 3, Duration.ofSeconds(30)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("freshness-ttl-days");
    }

    @Test
    void max_attempts_must_be_at_least_one() {
        assertThatThrownBy(() -> valid(true, "0 0 * * * *", "", 7, 0, Duration.ofSeconds(30)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("max-attempts");
    }

    @Test
    void retry_backoff_must_be_positive() {
        assertThatThrownBy(() -> valid(true, "0 0 * * * *", "", 7, 3, Duration.ZERO))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("retry-backoff");
        assertThatThrownBy(() -> valid(true, "0 0 * * * *", "", 7, 3, Duration.ofSeconds(-1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("retry-backoff");
        assertThatThrownBy(() -> valid(true, "0 0 * * * *", "", 7, 3, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("retry-backoff");
    }

    @Test
    void source_timeout_must_be_positive() {
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                Duration.ZERO,
                STALE_RUN_THRESHOLD,
                200,
                BACKFILL_TIMEOUT
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("source-timeout");
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                Duration.ofSeconds(-1),
                STALE_RUN_THRESHOLD,
                200,
                BACKFILL_TIMEOUT
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("source-timeout");
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                null,
                STALE_RUN_THRESHOLD,
                200,
                BACKFILL_TIMEOUT
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("source-timeout");
    }

    @Test
    void stale_run_threshold_must_be_positive() {
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                SOURCE_TIMEOUT,
                Duration.ZERO,
                200,
                BACKFILL_TIMEOUT
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("stale-run-threshold");
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                SOURCE_TIMEOUT,
                Duration.ofSeconds(-1),
                200,
                BACKFILL_TIMEOUT
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("stale-run-threshold");
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                SOURCE_TIMEOUT,
                null,
                200,
                BACKFILL_TIMEOUT
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("stale-run-threshold");
    }

    @Test
    void backfill_max_batches_must_be_at_least_one() {
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                SOURCE_TIMEOUT,
                STALE_RUN_THRESHOLD,
                0,
                BACKFILL_TIMEOUT
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("backfill-max-batches");
    }

    @Test
    void backfill_timeout_must_be_positive() {
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                SOURCE_TIMEOUT,
                STALE_RUN_THRESHOLD,
                200,
                Duration.ZERO
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("backfill-timeout");
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                SOURCE_TIMEOUT,
                STALE_RUN_THRESHOLD,
                200,
                Duration.ofSeconds(-1)
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("backfill-timeout");
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(
                true,
                "0 0 * * * *",
                "",
                7,
                3,
                Duration.ofSeconds(30),
                SOURCE_TIMEOUT,
                STALE_RUN_THRESHOLD,
                200,
                null
            )
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("backfill-timeout");
    }

    @Test
    void null_or_blank_drop_directory_is_normalized_to_empty() {
        assertThat(valid(true, "0 0 * * * *", null, 7, 3, Duration.ofSeconds(30)).dropDirectory()).isEmpty();
        assertThat(valid(true, "0 0 * * * *", "   ", 7, 3, Duration.ofSeconds(30)).dropDirectory()).isEmpty();
    }
}
