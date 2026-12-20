package com.okta.developer.mfg.web.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class TokenBucketTest {

    private static final Instant T0 = Instant.parse("2026-12-18T00:00:00Z");

    @Test
    void consumesAtMostCapacityAndReportsRetryAfter() {
        TokenBucket bucket = new TokenBucket(2, 1.0);

        TokenBucket.Decision first = bucket.consume(T0);
        assertThat(first.allowed()).isTrue();
        assertThat(first.limit()).isEqualTo(2);
        assertThat(first.remaining()).isEqualTo(1);

        TokenBucket.Decision second = bucket.consume(T0);
        assertThat(second.allowed()).isTrue();
        assertThat(second.remaining()).isZero();

        TokenBucket.Decision third = bucket.consume(T0);
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfterSeconds()).isEqualTo(1);
        assertThat(third.remaining()).isZero();

        assertThat(bucket.tryConsume(T0)).isFalse();
        assertThat(bucket.remainingTokens(T0)).isZero();
    }

    @Test
    void refillsOneTokenPerSecondAndRefusesWhenEmpty() {
        TokenBucket bucket = new TokenBucket(2, 1.0);
        assertThat(bucket.tryConsume(T0)).isTrue();
        assertThat(bucket.tryConsume(T0)).isTrue();
        assertThat(bucket.tryConsume(T0)).isFalse();

        Instant t1 = T0.plusSeconds(1);
        assertThat(bucket.tryConsume(t1)).isTrue();
        assertThat(bucket.tryConsume(t1)).isFalse();
        assertThat(bucket.remainingTokens(t1)).isBetween(0.0, 2.0);
    }

    @Test
    void refillIsCappedAtCapacity() {
        TokenBucket bucket = new TokenBucket(2, 1.0);
        assertThat(bucket.tryConsume(T0)).isTrue();
        assertThat(bucket.tryConsume(T0)).isTrue();

        Instant later = T0.plusSeconds(10);
        assertThat(bucket.remainingTokens(later)).isEqualTo(2.0);
        assertThat(bucket.tryConsume(later)).isTrue();
        assertThat(bucket.remainingTokens(later)).isEqualTo(1.0);
        assertThat(bucket.tryConsume(later)).isTrue();
        assertThat(bucket.tryConsume(later)).isFalse();
        assertThat(bucket.remainingTokens(later)).isZero();
    }

    @Test
    void remainingTokensNeverLeavesBoundsAcrossOperations() {
        TokenBucket bucket = new TokenBucket(2, 1.0);
        Instant now = T0;
        for (int i = 0; i < 20; i++) {
            bucket.consume(now);
            double remaining = bucket.remainingTokens(now);
            assertThat(remaining).isBetween(0.0, 2.0);
            now = now.plusMillis(250);
        }
    }
}
