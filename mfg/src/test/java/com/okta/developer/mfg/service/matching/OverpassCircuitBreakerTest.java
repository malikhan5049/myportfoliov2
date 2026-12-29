package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class OverpassCircuitBreakerTest {

    private static final Instant BASE = Instant.parse("2026-12-29T10:00:00Z");

    @Test
    void opens_after_five_failures_in_five_minutes_and_half_opens_after_sixty_seconds() {
        MutableClock clock = new MutableClock(BASE);
        OverpassCircuitBreaker breaker = new OverpassCircuitBreaker(clock);

        assertThat(breaker.isOpen()).isFalse();
        assertThat(breaker.stateCode()).isZero();
        assertThat(breaker.allowRequest()).isTrue();
        breaker.recordSuccess();

        for (int i = 0; i < 4; i++) {
            breaker.recordFailure();
            clock.advance(Duration.ofSeconds(10));
            assertThat(breaker.isOpen()).isFalse();
            assertThat(breaker.allowRequest()).isTrue();
        }
        breaker.recordSuccess();
        for (int i = 0; i < 4; i++) {
            breaker.recordFailure();
        }
        assertThat(breaker.isOpen()).isFalse();

        breaker.recordFailure();
        assertThat(breaker.isOpen()).isTrue();
        assertThat(breaker.stateCode()).isEqualTo(2);
        assertThat(breaker.allowRequest()).isFalse();

        clock.advance(Duration.ofSeconds(59));
        assertThat(breaker.allowRequest()).isFalse();

        clock.advance(Duration.ofSeconds(1));
        assertThat(breaker.isOpen()).isFalse();
        assertThat(breaker.stateCode()).isEqualTo(1);
        assertThat(breaker.allowRequest()).isTrue();
        assertThat(breaker.allowRequest()).isFalse();

        breaker.recordSuccess();
        assertThat(breaker.isOpen()).isFalse();
        assertThat(breaker.stateCode()).isZero();
        assertThat(breaker.allowRequest()).isTrue();

        for (int i = 0; i < 5; i++) {
            breaker.recordFailure();
        }
        assertThat(breaker.isOpen()).isTrue();
        clock.advance(Duration.ofSeconds(60));
        assertThat(breaker.allowRequest()).isTrue();
        breaker.recordFailure();
        assertThat(breaker.isOpen()).isTrue();
        assertThat(breaker.allowRequest()).isFalse();
        clock.advance(Duration.ofSeconds(60));
        assertThat(breaker.allowRequest()).isTrue();
    }

    @Test
    void abandoned_half_open_probe_can_be_reclaimed() {
        MutableClock clock = new MutableClock(BASE);
        OverpassCircuitBreaker breaker = new OverpassCircuitBreaker(clock);

        for (int i = 0; i < 5; i++) {
            breaker.recordFailure();
        }
        clock.advance(Duration.ofSeconds(60));
        assertThat(breaker.allowRequest()).as("first half-open probe").isTrue();
        assertThat(breaker.allowRequest()).as("second probe blocked while first in flight").isFalse();

        breaker.abandonProbe();

        assertThat(breaker.stateCode()).isEqualTo(1);
        assertThat(breaker.allowRequest()).as("abandoned probe is re-claimable").isTrue();
        assertThat(breaker.allowRequest()).as("re-claimed probe blocks another").isFalse();

        breaker.recordSuccess();
        assertThat(breaker.isOpen()).isFalse();
        assertThat(breaker.stateCode()).isZero();
    }

    @Test
    void failures_older_than_five_minutes_do_not_open_the_circuit() {
        MutableClock clock = new MutableClock(BASE);
        OverpassCircuitBreaker breaker = new OverpassCircuitBreaker(clock);

        for (int i = 0; i < 10; i++) {
            breaker.recordFailure();
            assertThat(breaker.isOpen()).isFalse();
            clock.advance(Duration.ofSeconds(301));
        }

        for (int i = 0; i < 4; i++) {
            breaker.recordFailure();
        }
        assertThat(breaker.isOpen()).isFalse();
        breaker.recordFailure();
        assertThat(breaker.isOpen()).isTrue();
    }
}
