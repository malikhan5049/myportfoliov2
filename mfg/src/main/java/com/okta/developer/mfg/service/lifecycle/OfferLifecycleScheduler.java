package com.okta.developer.mfg.service.lifecycle;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs {@link OfferLifecycleService} hourly on the configured cron. The bean only exists while
 * {@code mfg.lifecycle.enabled=true}, so tests and local debugging can switch the schedule off without touching the
 * service.
 */
@Component
@ConditionalOnProperty(name = "mfg.lifecycle.enabled", havingValue = "true", matchIfMissing = true)
public class OfferLifecycleScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(OfferLifecycleScheduler.class);

    private final OfferLifecycleService lifecycle;

    public OfferLifecycleScheduler(OfferLifecycleService lifecycle) {
        this.lifecycle = lifecycle;
    }

    @Scheduled(cron = "${mfg.lifecycle.cron:0 0 * * * *}")
    public void runScheduled() {
        lifecycle
            .runOnce(Instant.now())
            .subscribe(
                summary -> LOG.info("Offer lifecycle run completed: {}", summary),
                error -> LOG.error("Offer lifecycle run failed", error)
            );
    }
}
