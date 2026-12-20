package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class OfferLifecyclePropertiesTest {

    @Test
    void defaults_are_valid_and_preserved() {
        OfferLifecycleProperties properties = new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            "incoming",
            7,
            3,
            Duration.ofSeconds(30)
        );

        assertThat(properties.enabled()).isTrue();
        assertThat(properties.cron()).isEqualTo("0 0 * * * *");
        assertThat(properties.dropDirectory()).isEqualTo("incoming");
        assertThat(properties.freshnessTtlDays()).isEqualTo(7);
        assertThat(properties.maxAttempts()).isEqualTo(3);
        assertThat(properties.retryBackoff()).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void freshness_ttl_days_must_be_at_least_one() {
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(true, "0 0 * * * *", "", 0, 3, Duration.ofSeconds(30))
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("freshness-ttl-days");
    }

    @Test
    void max_attempts_must_be_at_least_one() {
        assertThatThrownBy(() ->
            new OfferLifecycleProperties(true, "0 0 * * * *", "", 7, 0, Duration.ofSeconds(30))
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("max-attempts");
    }

    @Test
    void retry_backoff_must_be_positive() {
        assertThatThrownBy(() -> new OfferLifecycleProperties(true, "0 0 * * * *", "", 7, 3, Duration.ZERO))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("retry-backoff");
        assertThatThrownBy(() -> new OfferLifecycleProperties(true, "0 0 * * * *", "", 7, 3, Duration.ofSeconds(-1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("retry-backoff");
        assertThatThrownBy(() -> new OfferLifecycleProperties(true, "0 0 * * * *", "", 7, 3, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("retry-backoff");
    }

    @Test
    void null_or_blank_drop_directory_is_normalized_to_empty() {
        assertThat(
            new OfferLifecycleProperties(true, "0 0 * * * *", null, 7, 3, Duration.ofSeconds(30)).dropDirectory()
        ).isEmpty();
        assertThat(
            new OfferLifecycleProperties(true, "0 0 * * * *", "   ", 7, 3, Duration.ofSeconds(30)).dropDirectory()
        ).isEmpty();
    }
}
