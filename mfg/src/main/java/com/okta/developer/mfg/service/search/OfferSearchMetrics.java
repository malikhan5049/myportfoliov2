package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.repository.OfferSummary;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Records the nearby-search counters and timers: the size of the servable stream, the per-source distribution of the
 * returned page, offers excluded by freshness per source, - when nearby business matching is on - match methods and
 * unmatched channels, plus the Phase 1 resilience meters: per-phase search duration, rejected (bulkhead-full) searches
 * and timed-out searches. Micrometer base names omit the Prometheus {@code _total} suffix, which the Prometheus export
 * renders for counters.
 */
@Component
public class OfferSearchMetrics {

    static final String SERVABLE = "mfg.offers.servable";
    static final String FRESHNESS_EXCLUDED = "mfg.offers.freshness.excluded";
    static final String SOURCE_DISTRIBUTION = "mfg.offer.search.source.distribution";
    static final String MATCH = "mfg.offer.match";
    static final String UNMATCHED = "mfg.offer.unmatched";
    static final String PHASE = "mfg.offer.search.phase";
    static final String REJECTED = "mfg.offer.search.rejected";
    static final String TIMEOUT = "mfg.offer.search.timeout";

    private static final String TAG_SOURCE = "source";
    private static final String TAG_METHOD = "method";
    private static final String TAG_CHANNEL = "channel";
    private static final String TAG_PHASE = "phase";
    private static final String TAG_REASON = "reason";

    private final MeterRegistry registry;

    public OfferSearchMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** Counts the deduped eligible stream size for one search. */
    public void recordServable(long count) {
        Counter.builder(SERVABLE).register(registry).increment(Math.max(count, 0L));
    }

    /** Counts one offer excluded by freshness for {@code sourceId}. */
    public void recordFreshnessExcluded(String sourceId) {
        if (sourceId == null || sourceId.isBlank()) {
            return;
        }
        increment(FRESHNESS_EXCLUDED, TAG_SOURCE, sourceId, 1);
    }

    /** Counts one row per source on the returned page. */
    public void recordSourceDistribution(List<OfferSummary> page) {
        if (page == null || page.isEmpty()) {
            return;
        }
        Map<String, Long> counts = new LinkedHashMap<>();
        for (OfferSummary offer : page) {
            if (offer == null) {
                continue;
            }
            String source = offer.sourceId() == null ? "" : offer.sourceId();
            counts.merge(source, 1L, Long::sum);
        }
        for (Map.Entry<String, Long> entry : counts.entrySet()) {
            increment(SOURCE_DISTRIBUTION, TAG_SOURCE, entry.getKey(), entry.getValue());
        }
    }

    /** Counts one page row by match method. */
    public void recordMatch(String method) {
        if (method == null || method.isBlank()) {
            return;
        }
        increment(MATCH, TAG_METHOD, method, 1);
    }

    /** Counts one page row without an anchor by channel. */
    public void recordUnmatched(String channel) {
        if (channel == null || channel.isBlank()) {
            return;
        }
        increment(UNMATCHED, TAG_CHANNEL, channel, 1);
    }

    /** Records the duration of one search phase ({@code candidate_fetch}, {@code build_response}, {@code total}). */
    public void recordPhase(String phase, Duration duration) {
        if (phase == null || phase.isBlank() || duration == null || duration.isNegative()) {
            return;
        }
        Timer.builder(PHASE).tag(TAG_PHASE, phase).register(registry).record(duration);
    }

    /** Counts one search rejected by the bulkhead for {@code reason}. */
    public void recordRejected(String reason) {
        if (reason == null || reason.isBlank()) {
            return;
        }
        increment(REJECTED, TAG_REASON, reason, 1);
    }

    /** Counts one search that exceeded the overall deadline. */
    public void recordTimeout() {
        Counter.builder(TIMEOUT).register(registry).increment();
    }

    private void increment(String name, String tagKey, String tagValue, long amount) {
        Counter.builder(name).tag(tagKey, tagValue).register(registry).increment(amount);
    }
}
