package com.okta.developer.mfg.service.matching;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import org.springframework.stereotype.Component;

/**
 * Circuit breaker protecting the Overpass provider. Five failures within five minutes open the circuit for sixty
 * seconds; after that a single half-open probe is allowed. A successful probe closes the circuit and clears the
 * failure history, while a failed probe reopens it for another sixty seconds. State metric codes are 0 closed,
 * 1 half-open and 2 open.
 */
@Component
public class OverpassCircuitBreaker {

    static final int FAILURE_THRESHOLD = 5;
    static final Duration FAILURE_WINDOW = Duration.ofMinutes(5);
    static final Duration OPEN_DURATION = Duration.ofSeconds(60);

    private enum State {
        CLOSED,
        HALF_OPEN,
        OPEN,
    }

    private final Clock clock;
    private final Object lock = new Object();
    private final Deque<Instant> failures = new ArrayDeque<>();
    private State state = State.CLOSED;
    private Instant openUntil;
    private boolean probeInFlight;

    public OverpassCircuitBreaker(Clock clock) {
        this.clock = clock;
    }

    /** Returns {@code true} when a provider request may be attempted. In half-open state only one probe is allowed. */
    public boolean allowRequest() {
        synchronized (lock) {
            Instant now = clock.instant();
            refresh(now);
            if (state == State.CLOSED) {
                return true;
            }
            if (state == State.OPEN) {
                return false;
            }
            if (probeInFlight) {
                return false;
            }
            probeInFlight = true;
            return true;
        }
    }

    /** Records a successful provider call; closes the circuit and clears the failure history. */
    public void recordSuccess() {
        synchronized (lock) {
            Instant now = clock.instant();
            refresh(now);
            failures.clear();
            state = State.CLOSED;
            openUntil = null;
            probeInFlight = false;
        }
    }

    /** Records a provider failure; opens after five failures in five minutes and reopens on a failed probe. */
    public void recordFailure() {
        synchronized (lock) {
            Instant now = clock.instant();
            refresh(now);
            if (state == State.HALF_OPEN) {
                open(now);
                return;
            }
            if (state == State.OPEN) {
                return;
            }
            failures.addLast(now);
            Instant cutoff = now.minus(FAILURE_WINDOW);
            while (!failures.isEmpty() && failures.peekFirst().isBefore(cutoff)) {
                failures.removeFirst();
            }
            if (failures.size() >= FAILURE_THRESHOLD) {
                open(now);
            }
        }
    }

    /** True only while the circuit is open (a half-open circuit is not considered open). */
    public boolean isOpen() {
        synchronized (lock) {
            refresh(clock.instant());
            return state == State.OPEN;
        }
    }

    /** Metric value: 0 closed, 1 half-open, 2 open. */
    public int stateCode() {
        synchronized (lock) {
            refresh(clock.instant());
            return switch (state) {
                case CLOSED -> 0;
                case HALF_OPEN -> 1;
                case OPEN -> 2;
            };
        }
    }

    /** Releases a half-open probe slot when the caller could not actually start a provider request. */
    void abandonProbe() {
        synchronized (lock) {
            if (state == State.HALF_OPEN) {
                probeInFlight = false;
            }
        }
    }

    private void refresh(Instant now) {
        if (state == State.OPEN && openUntil != null && !now.isBefore(openUntil)) {
            state = State.HALF_OPEN;
            probeInFlight = false;
        }
    }

    private void open(Instant now) {
        state = State.OPEN;
        openUntil = now.plus(OPEN_DURATION);
        probeInFlight = false;
        failures.clear();
    }
}
