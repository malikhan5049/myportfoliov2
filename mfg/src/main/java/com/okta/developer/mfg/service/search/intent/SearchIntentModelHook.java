package com.okta.developer.mfg.service.search.intent;

import reactor.core.publisher.Mono;

/**
 * Optional refinement hook for natural-language search intent. When {@code mfg.intent.model-hook-enabled=true} and a
 * bean implementing this interface exists, {@link SearchIntentService} calls it with the original text and the
 * deterministic parse; an empty result or an error falls back to the deterministic intent. The default deployment
 * registers no implementation.
 */
public interface SearchIntentModelHook {
    Mono<SearchIntent> refine(String text, SearchIntent deterministic);
}
