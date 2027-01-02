package com.okta.developer.mfg.service.importer;

import java.util.List;
import reactor.core.publisher.Flux;

/**
 * A {@link SourceAdapter} over an in-memory list, so a test can drive one row through the importer without a file.
 * {@link #fetch()} replays the same rows on every subscription.
 */
public class ListSourceAdapter implements SourceAdapter {

    private final List<SourceRow> rows;
    private final SourceDescriptor descriptor;

    public ListSourceAdapter(List<SourceRow> rows) {
        this(rows, SourceDescriptor.legacySource());
    }

    public ListSourceAdapter(List<SourceRow> rows, SourceDescriptor descriptor) {
        this.rows = List.copyOf(rows);
        this.descriptor = descriptor;
    }

    @Override
    public Flux<SourceRow> fetch() {
        return Flux.fromIterable(rows);
    }

    @Override
    public SourceDescriptor descriptor() {
        return descriptor;
    }
}
