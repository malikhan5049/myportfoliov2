package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.config.NearbyProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Client-side Overpass request budget: at most {@code maxConcurrentRequests} requests in flight, at least
 * {@code minRequestIntervalMillis} between request starts, and at most {@code maxRequestsPerHour} starts in a rolling
 * hour. Requests are rejected immediately with {@link OverpassBusyException} rather than queued, so a busy provider
 * degrades to cached or empty results instead of holding a user request open.
 */
@Component
public class OverpassRateLimiter {

    private static final Duration HOUR = Duration.ofHours(1);

    private final int maxConcurrent;
    private final long minIntervalMillis;
    private final int maxPerHour;
    private final Clock clock;
    private final Object lock = new Object();
    private final AtomicInteger inFlight = new AtomicInteger();
    private final Deque<Instant> requestStarts = new ArrayDeque<>();
    private Instant lastStart;
    private Instant deferredUntil;

    public OverpassRateLimiter(NearbyProperties properties, Clock clock) {
        NearbyProperties.OverpassProperties overpass = properties.overpass();
        this.maxConcurrent = overpass.maxConcurrentRequests();
        this.minIntervalMillis = overpass.minRequestIntervalMillis();
        this.maxPerHour = overpass.maxRequestsPerHour();
        this.clock = clock;
    }

    /**
     * Acquires one request permit. Emits {@link OverpassBusyException} when the hour budget is exhausted, another
     * request is in flight, the minimum interval has not elapsed, or a provider {@code Retry-After} defer is active.
     */
    public Mono<Void> acquire() {
        return Mono.defer(() -> {
            Instant now = clock.instant();
            synchronized (lock) {
                prune(now);
                if (deferredUntil != null && now.isBefore(deferredUntil)) {
                    return Mono.error(new OverpassBusyException("Overpass provider deferred until retry-after"));
                }
                if (inFlight.get() >= maxConcurrent) {
                    return Mono.error(new OverpassBusyException("Overpass concurrency limit reached"));
                }
                if (lastStart != null && now.isBefore(lastStart.plusMillis(minIntervalMillis))) {
                    return Mono.error(new OverpassBusyException("Overpass minimum request interval not elapsed"));
                }
                if (requestStarts.size() >= maxPerHour) {
                    return Mono.error(new OverpassBusyException("Overpass hourly request budget exhausted"));
                }
                inFlight.incrementAndGet();
                lastStart = now;
                requestStarts.addLast(now);
            }
            return Mono.empty();
        });
    }

    /** Releases a permit acquired by {@link #acquire()}; safe to call more than once. */
    public Mono<Void> release() {
        return Mono.fromRunnable(() -> inFlight.updateAndGet(current -> current > 0 ? current - 1 : 0));
    }

    /** Records a provider {@code Retry-After} instant: no request may start before it. */
    public void deferUntil(Instant retryAfter) {
        if (retryAfter == null) {
            return;
        }
        synchronized (lock) {
            if (deferredUntil == null || retryAfter.isAfter(deferredUntil)) {
                deferredUntil = retryAfter;
            }
        }
    }

    private void prune(Instant now) {
        Instant cutoff = now.minus(HOUR);
        while (!requestStarts.isEmpty() && requestStarts.peekFirst().isBefore(cutoff)) {
            requestStarts.removeFirst();
        }
    }
}
