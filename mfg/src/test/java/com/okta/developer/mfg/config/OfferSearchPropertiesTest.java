package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class OfferSearchPropertiesTest {

    @Test
    void defaults_are_valid_and_preserved() {
        OfferSearchProperties properties = new OfferSearchProperties(
            Duration.ofSeconds(5),
            32,
            Duration.ofSeconds(1)
        );

        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.maxConcurrent()).isEqualTo(32);
        assertThat(properties.slowThreshold()).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void rejects_non_positive_timeout() {
        assertThatThrownBy(() -> new OfferSearchProperties(null, 32, Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.timeout");
        assertThatThrownBy(() -> new OfferSearchProperties(Duration.ZERO, 32, Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.timeout");
        assertThatThrownBy(() -> new OfferSearchProperties(Duration.ofMillis(-1), 32, Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.timeout");
    }

    @Test
    void rejects_non_positive_max_concurrent() {
        assertThatThrownBy(() -> new OfferSearchProperties(Duration.ofSeconds(5), 0, Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.max-concurrent");
        assertThatThrownBy(() -> new OfferSearchProperties(Duration.ofSeconds(5), -2, Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.max-concurrent");
    }

    @Test
    void rejects_non_positive_slow_threshold() {
        assertThatThrownBy(() -> new OfferSearchProperties(Duration.ofSeconds(5), 32, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.slow-threshold");
        assertThatThrownBy(() -> new OfferSearchProperties(Duration.ofSeconds(5), 32, Duration.ZERO))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.slow-threshold");
        assertThatThrownBy(() -> new OfferSearchProperties(Duration.ofSeconds(5), 32, Duration.ofMillis(-1)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.search.slow-threshold");
    }
}
