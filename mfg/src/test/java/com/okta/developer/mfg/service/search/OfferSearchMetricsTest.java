package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.repository.OfferSummary;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class OfferSearchMetricsTest {

    private static final String SERVABLE = "mfg.offers.servable";
    private static final String FRESHNESS_EXCLUDED = "mfg.offers.freshness.excluded";
    private static final String SOURCE_DISTRIBUTION = "mfg.offer.search.source.distribution";
    private static final String MATCH = "mfg.offer.match";
    private static final String UNMATCHED = "mfg.offer.unmatched";
    private static final String PHASE = "mfg.offer.search.phase";
    private static final String REJECTED = "mfg.offer.search.rejected";
    private static final String TIMEOUT = "mfg.offer.search.timeout";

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

    @Test
    void records_phase_timers_rejected_and_timeout_with_expected_meter_names() {
        metrics.recordPhase("candidate_fetch", Duration.ofMillis(20));
        metrics.recordPhase("total", Duration.ofMillis(35));
        metrics.recordRejected("busy");
        metrics.recordRejected("busy");
        metrics.recordTimeout();

        assertThat(registry.get(PHASE).tag("phase", "candidate_fetch").timer().count()).isEqualTo(1L);
        assertThat(registry.get(PHASE).tag("phase", "candidate_fetch").timer().totalTime(TimeUnit.MILLISECONDS)).isGreaterThan(
            0d
        );
        assertThat(registry.get(PHASE).tag("phase", "total").timer().count()).isEqualTo(1L);
        assertThat(registry.get(REJECTED).tag("reason", "busy").counter().count()).isEqualTo(2.0);
        assertThat(registry.get(TIMEOUT).counter().count()).isEqualTo(1.0);
    }

    @Test
    void null_or_invalid_phase_durations_and_rejection_reasons_do_not_register_meters() {
        metrics.recordPhase(null, Duration.ofMillis(1));
        metrics.recordPhase("  ", Duration.ofMillis(1));
        metrics.recordPhase("total", null);
        metrics.recordPhase("total", Duration.ofMillis(-1));
        metrics.recordRejected(null);
        metrics.recordRejected(" ");

        assertThat(registry.find(PHASE).timers()).isEmpty();
        assertThat(registry.find(REJECTED).counters()).isEmpty();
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
            "NONE",
            null,
            false
        );
    }
}
