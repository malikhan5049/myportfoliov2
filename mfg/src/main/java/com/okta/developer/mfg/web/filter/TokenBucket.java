package com.okta.developer.mfg.web.filter;

import java.time.Duration;
import java.time.Instant;

/**
 * A single client's token bucket. Starts full at {@code capacity} tokens and refills continuously at
 * {@code refillPerSecond}, capped at capacity. Thread-safe: the reactive server may touch one bucket concurrently.
 */
public final class TokenBucket {

    public record Decision(boolean allowed, long retryAfterSeconds, long limit, long remaining, long resetSeconds) {}

    private final int capacity;
    private final double refillPerSecond;
    private double tokens;
    private Instant lastRefill;

    public TokenBucket(int capacity, double refillPerSecond) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        if (!(refillPerSecond > 0)) {
            throw new IllegalArgumentException("refillPerSecond must be positive");
        }
        this.capacity = capacity;
        this.refillPerSecond = refillPerSecond;
        this.tokens = capacity;
        this.lastRefill = null;
    }

    /**
     * Attempts to take one token at {@code now}, refilling elapsed time first.
     */
    public synchronized Decision consume(Instant now) {
        refill(now);
        if (tokens >= 1.0) {
            tokens -= 1.0;
            tokens = clamp(tokens);
            return new Decision(true, 0L, capacity, (long) Math.floor(tokens), resetSeconds());
        }
        return new Decision(false, retryAfterInternal(), capacity, (long) Math.floor(tokens), resetSeconds());
    }

    public synchronized boolean tryConsume(Instant now) {
        return consume(now).allowed();
    }

    public synchronized long retryAfterSeconds(Instant now) {
        refill(now);
        return retryAfterInternal();
    }

    public synchronized double remainingTokens(Instant now) {
        refill(now);
        return clamp(tokens);
    }

    private void refill(Instant now) {
        if (lastRefill == null) {
            lastRefill = now;
            return;
        }
        if (now.isAfter(lastRefill)) {
            double elapsedSeconds = Duration.between(lastRefill, now).toNanos() / 1_000_000_000.0;
            tokens = Math.min(capacity, tokens + elapsedSeconds * refillPerSecond);
            lastRefill = now;
        }
    }

    private long retryAfterInternal() {
        long seconds = (long) Math.ceil((1.0 - tokens) / refillPerSecond);
        return Math.max(1L, seconds);
    }

    private long resetSeconds() {
        long seconds = (long) Math.ceil(Math.max(0.0, capacity - tokens) / refillPerSecond);
        return Math.max(0L, seconds);
    }

    private double clamp(double value) {
        return Math.max(0.0, Math.min(capacity, value));
    }
}
