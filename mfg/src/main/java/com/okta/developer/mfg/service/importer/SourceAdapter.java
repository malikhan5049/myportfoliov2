package com.okta.developer.mfg.service.importer;

import reactor.core.publisher.Flux;

/**
 * A source of offer rows. {@link #fetch()} is re-subscribable: each subscription re-reads the underlying data
 * instead of replaying an exhausted stream, because the import path may legitimately run twice in one process.
 */
public interface SourceAdapter {
    Flux<SourceRow> fetch();
}
