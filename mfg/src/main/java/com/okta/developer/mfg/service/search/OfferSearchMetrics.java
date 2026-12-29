package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.repository.OfferSummary;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Records the nearby-search counters: the size of the servable stream, the per-source distribution of the returned
 * page, offers excluded by freshness per source, and - when nearby business matching is on - match methods and
 * unmatched channels. Micrometer base names omit the Prometheus {@code _total} suffix, which the Prometheus export
 * renders for counters.
 */
@Component
public class OfferSearchMetrics {

    static final String SERVABLE = "mfg.offers.servable";
    static final String FRESHNESS_EXCLUDED = "mfg.offers.freshness.excluded";
    static final String SOURCE_DISTRIBUTION = "mfg.offer.search.source.distribution";
    static final String MATCH = "mfg.offer.match";
    static final String UNMATCHED = "mfg.offer.unmatched";

    private static final String TAG_SOURCE = "source";
    private static final String TAG_METHOD = "method";
    private static final String TAG_CHANNEL = "channel";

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

    private void increment(String name, String tagKey, String tagValue, long amount) {
        Counter.builder(name).tag(tagKey, tagValue).register(registry).increment(amount);
    }
}
