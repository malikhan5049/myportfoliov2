package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.config.NearbyProperties;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class OverpassRateLimiterTest {

    private static final Instant BASE = Instant.parse("2026-12-29T10:00:00Z");

    private static NearbyProperties properties(int maxConcurrent, long minIntervalMillis, int maxPerHour) {
        return new NearbyProperties(
            15000,
            new NearbyProperties.OverpassProperties(
                true,
                NearbyProperties.DEFAULT_OVERPASS_URL,
                24,
                7,
                4000,
                maxConcurrent,
                minIntervalMillis,
                maxPerHour
            )
        );
    }

    @Test
    void enforces_min_two_seconds_between_starts_and_hourly_cap_of_120() {
        MutableClock clock = new MutableClock(BASE);
        OverpassRateLimiter limiter = new OverpassRateLimiter(properties(1, 2000L, 120), clock);

        assertThatCode(() -> limiter.acquire().block().release()).doesNotThrowAnyException();

        assertThatThrownBy(() -> limiter.acquire().block()).isInstanceOf(OverpassBusyException.class);

        clock.advance(Duration.ofMillis(1999));
        assertThatThrownBy(() -> limiter.acquire().block()).isInstanceOf(OverpassBusyException.class);

        clock.advance(Duration.ofMillis(1));
        assertThatCode(() -> limiter.acquire().block().release()).doesNotThrowAnyException();

        for (int i = 0; i < 118; i++) {
            clock.advance(Duration.ofMillis(2000));
            assertThatCode(() -> limiter.acquire().block().release()).doesNotThrowAnyException();
        }

        clock.advance(Duration.ofMillis(2000));
        assertThatThrownBy(() -> limiter.acquire().block()).isInstanceOf(OverpassBusyException.class);

        clock.advance(Duration.ofHours(1));
        assertThatCode(() -> limiter.acquire().block().release()).doesNotThrowAnyException();
    }

    @Test
    void allows_only_one_concurrent_request_and_permit_release_is_idempotent() {
        MutableClock clock = new MutableClock(BASE);
        OverpassRateLimiter limiter = new OverpassRateLimiter(properties(1, 0L, 120), clock);

        OverpassRateLimiter.Permit first = limiter.acquire().block();
        assertThatThrownBy(() -> limiter.acquire().block()).isInstanceOf(OverpassBusyException.class);

        first.release();
        assertThat(first.isReleased()).isTrue();
        // A second release must not decrement the in-flight count for a later permit.
        first.release();

        OverpassRateLimiter.Permit second = limiter.acquire().block();
        first.release();
        assertThatThrownBy(() -> limiter.acquire().block())
            .as("releasing the first permit again must not free the second permit's slot")
            .isInstanceOf(OverpassBusyException.class);
        second.release();
        assertThatCode(() -> limiter.acquire().block().release()).doesNotThrowAnyException();
    }

    @Test
    void defer_until_blocks_requests_until_retry_after_instant() {
        MutableClock clock = new MutableClock(BASE);
        OverpassRateLimiter limiter = new OverpassRateLimiter(properties(1, 0L, 120), clock);

        limiter.deferUntil(clock.instant().plusSeconds(2));

        assertThatThrownBy(() -> limiter.acquire().block()).isInstanceOf(OverpassBusyException.class);

        clock.advance(Duration.ofMillis(1999));
        assertThatThrownBy(() -> limiter.acquire().block()).isInstanceOf(OverpassBusyException.class);

        clock.advance(Duration.ofMillis(1));
        assertThatCode(() -> limiter.acquire().block().release()).doesNotThrowAnyException();
    }
}
