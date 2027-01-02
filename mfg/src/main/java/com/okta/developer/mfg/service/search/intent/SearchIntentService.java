package com.okta.developer.mfg.service.search.intent;

import com.okta.developer.mfg.config.SearchIntentProperties;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Orchestrates the deterministic {@link SearchIntentParser} with the optional {@link SearchIntentModelHook}. The hook
 * only runs when {@code mfg.intent.model-hook-enabled=true} and an implementation bean is available; an empty or
 * failing hook falls back to the deterministic intent so search never breaks because of the model.
 */
@Service
public class SearchIntentService {

    private final SearchIntentParser parser;
    private final SearchIntentProperties properties;
    private final ObjectProvider<SearchIntentModelHook> hooks;

    public SearchIntentService(SearchIntentParser parser, SearchIntentProperties properties, ObjectProvider<SearchIntentModelHook> hooks) {
        this.parser = parser;
        this.properties = properties;
        this.hooks = hooks;
    }

    public Mono<SearchIntent> parse(String text) {
        SearchIntent deterministic = parser.parse(text);
        if (!properties.modelHookEnabled()) {
            return Mono.just(deterministic);
        }
        SearchIntentModelHook hook = hooks.getIfAvailable();
        if (hook == null) {
            return Mono.just(deterministic);
        }
        return Mono.defer(() -> hook.refine(text, deterministic))
            .filter(Objects::nonNull)
            .onErrorResume(error -> Mono.just(deterministic))
            .switchIfEmpty(Mono.fromSupplier(() -> deterministic));
    }
}
