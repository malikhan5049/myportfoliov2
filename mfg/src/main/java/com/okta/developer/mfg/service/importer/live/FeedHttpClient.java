package com.okta.developer.mfg.service.importer.live;

import java.time.Duration;
import reactor.core.publisher.Mono;

/**
 * Minimal HTTP text fetcher for live offer feeds. Implementations are re-subscribable, side-effect free on
 * construction and never retry; retry/backoff belongs to the ingestion service.
 */
public interface FeedHttpClient {
    Mono<String> getText(String url, Duration timeout, int maxBytes);
}
