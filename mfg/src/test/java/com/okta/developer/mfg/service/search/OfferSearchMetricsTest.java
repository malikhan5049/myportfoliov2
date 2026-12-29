package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.repository.OfferSummary;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;

class OfferSearchMetricsTest {

    private static final String SERVABLE = "mfg.offers.servable";
    private static final String FRESHNESS_EXCLUDED = "mfg.offers.freshness.excluded";
    private static final String SOURCE_DISTRIBUTION = "mfg.offer.search.source.distribution";
    private static final String MATCH = "mfg.offer.match";
    private static final String UNMATCHED = "mfg.offer.unmatched";

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final OfferSearchMetrics metrics = new OfferSearchMetrics(registry);

    @Test
    void records_servable_source_distribution_match_and_unmatched_with_expected_meter_names() {
        metrics.recordServable(12);
        metrics.recordFreshnessExcluded("panda");
        metrics.recordFreshnessExcluded("panda");
        metrics.recordSourceDistribution(List.of(offer(1L, "source-a"), offer(2L, "source-a"), offer(3L, "source-b")));
        metrics.recordMatch("BRAND");
        metrics.recordMatch("BRAND");
        metrics.recordMatch("NONE");
        metrics.recordUnmatched("ONLINE");
        metrics.recordUnmatched("IN_STORE");

        assertThat(registry.get(SERVABLE).counter().count()).isEqualTo(12.0);
        assertThat(registry.get(FRESHNESS_EXCLUDED).tag("source", "panda").counter().count()).isEqualTo(2.0);
        assertThat(registry.get(SOURCE_DISTRIBUTION).tag("source", "source-a").counter().count()).isEqualTo(2.0);
        assertThat(registry.get(SOURCE_DISTRIBUTION).tag("source", "source-b").counter().count()).isEqualTo(1.0);
        assertThat(registry.get(MATCH).tag("method", "BRAND").counter().count()).isEqualTo(2.0);
        assertThat(registry.get(MATCH).tag("method", "NONE").counter().count()).isEqualTo(1.0);
        assertThat(registry.get(UNMATCHED).tag("channel", "ONLINE").counter().count()).isEqualTo(1.0);
        assertThat(registry.get(UNMATCHED).tag("channel", "IN_STORE").counter().count()).isEqualTo(1.0);
    }

    @Test
    void blank_or_null_tags_do_not_register_meters_and_servable_never_goes_negative() {
        metrics.recordFreshnessExcluded(null);
        metrics.recordFreshnessExcluded("  ");
        metrics.recordMatch(null);
        metrics.recordMatch("");
        metrics.recordUnmatched(null);
        metrics.recordUnmatched(" ");
        metrics.recordSourceDistribution(List.of());
        metrics.recordServable(-5);

        assertThat(registry.find(FRESHNESS_EXCLUDED).counters()).isEmpty();
        assertThat(registry.find(MATCH).counters()).isEmpty();
        assertThat(registry.find(UNMATCHED).counters()).isEmpty();
        assertThat(registry.find(SOURCE_DISTRIBUTION).counters()).isEmpty();
        assertThat(registry.get(SERVABLE).counter().count()).isZero();
    }

    private static OfferSummary offer(Long id, String sourceId) {
        return new OfferSummary(
            id,
            "offer-" + id,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            sourceId,
            List.of(),
            List.of(),
            List.of(),
            null,
            null,
            "NONE"
        );
    }
}
