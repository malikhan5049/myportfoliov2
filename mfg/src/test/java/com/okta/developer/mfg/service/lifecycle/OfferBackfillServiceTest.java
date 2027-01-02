package com.okta.developer.mfg.service.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.BackfillOffer;
import com.okta.developer.mfg.repository.OfferBackfillRepository;
import com.okta.developer.mfg.service.matching.OfferMatchTermService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

class OfferBackfillServiceTest {

    private final OfferBackfillRepository repository = mock(OfferBackfillRepository.class);
    private final OfferTaxonomyService taxonomy = mock(OfferTaxonomyService.class);
    private final OfferMatchTermService matchTerms = mock(OfferMatchTermService.class);
    private final MfgFeatureProperties features = new MfgFeatureProperties(null, null, null);

    private static OfferLifecycleProperties properties(int maxBatches, Duration timeout) {
        return new OfferLifecycleProperties(
            true,
            "0 0 * * * *",
            "",
            7,
            3,
            Duration.ofSeconds(30),
            Duration.ofMinutes(2),
            Duration.ofMinutes(10),
            maxBatches,
            timeout
        );
    }

    private static BackfillOffer offer(long id) {
        return new BackfillOffer(
            id,
            1L,
            "SEED",
            "key-" + id,
            null,
            null,
            "t",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            "SA",
            "NATIONAL",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            false,
            false,
            null,
            null,
            null,
            null,
            null,
            "dedupe-" + id,
            null
        );
    }

    private OfferBackfillService service(OfferLifecycleProperties properties) {
        return new OfferBackfillService(repository, taxonomy, matchTerms, features, properties);
    }

    @Test
    void stops_after_the_configured_maximum_batch_count_and_returns_partial_totals() {
        when(repository.findNextBatch(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyInt(), anyInt())).thenAnswer(invocation -> {
            long afterId = invocation.getArgument(0);
            return Flux.just(offer(afterId + 1), offer(afterId + 2));
        });
        OfferBackfillService backfill = service(properties(3, Duration.ofMinutes(2)));

        OfferBackfillService.BackfillReport report = backfill.recomputeAll().block();

        assertThat(report).isNotNull();
        assertThat(report.offersScanned()).isEqualTo(6);
        verify(repository, times(3)).findNextBatch(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyInt(), anyInt());
    }

    @Test
    void stops_when_the_backfill_time_budget_is_exhausted_and_returns_partial_totals() {
        when(repository.findNextBatch(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyInt(), anyInt())).thenAnswer(invocation -> {
            long afterId = invocation.getArgument(0);
            return Flux.just(offer(afterId + 1)).delayElements(Duration.ofMillis(20));
        });
        OfferBackfillService backfill = service(properties(100_000, Duration.ofMillis(120)));

        long startNanos = System.nanoTime();
        OfferBackfillService.BackfillReport report = backfill.recomputeAll().block();
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startNanos);

        assertThat(report).isNotNull();
        assertThat(report.offersScanned()).isBetween(1, 20);
        assertThat(elapsed).isLessThan(Duration.ofSeconds(5));
        verify(repository, atMost(20)).findNextBatch(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyInt(), anyInt());
    }

    @Test
    void a_converged_backfill_stops_on_the_first_empty_batch() {
        when(repository.findNextBatch(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyInt(), anyInt())).thenReturn(Flux.empty());
        OfferBackfillService backfill = service(properties(200, Duration.ofMinutes(2)));

        OfferBackfillService.BackfillReport report = backfill.recomputeAll().block();

        assertThat(report).isNotNull();
        assertThat(report.offersScanned()).isZero();
        verify(repository, times(1)).findNextBatch(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyInt(), anyInt());
    }
}
