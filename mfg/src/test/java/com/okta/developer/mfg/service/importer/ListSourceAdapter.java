package com.okta.developer.mfg.service.importer;

import java.util.List;
import reactor.core.publisher.Flux;

/**
 * A {@link SourceAdapter} over an in-memory list, so a test can drive one row through the importer without a file.
 * {@link #fetch()} replays the same rows on every subscription.
 */
public class ListSourceAdapter implements SourceAdapter {

    private final List<SourceRow> rows;

    public ListSourceAdapter(List<SourceRow> rows) {
        this.rows = List.copyOf(rows);
    }

    @Override
    public Flux<SourceRow> fetch() {
        return Flux.fromIterable(rows);
    }
}
