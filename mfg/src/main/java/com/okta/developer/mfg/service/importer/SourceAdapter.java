package com.okta.developer.mfg.service.importer;

import reactor.core.publisher.Flux;

/**
 * A source of offer rows. {@link #fetch()} is re-subscribable: each subscription re-reads the underlying data
 * instead of replaying an exhausted stream, because the import path may legitimately run twice in one process.
 *
 * <p>{@link #descriptor()} names the source the rows belong to. The default keeps older lambdas and test adapters
 * compiling under the shared legacy source id.
 */
public interface SourceAdapter {
    Flux<SourceRow> fetch();

    default SourceDescriptor descriptor() {
        return SourceDescriptor.legacySource();
    }
}
