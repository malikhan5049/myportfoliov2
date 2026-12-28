package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties;
import com.okta.developer.mfg.service.importer.SourceAdapter;

/**
 * Creates a {@link SourceAdapter} for one configured source type. {@link #type()} matches the {@code type} field of
 * {@code mfg.sources.<sourceId>}, or the source key itself when {@code type} is omitted.
 */
public interface SourceAdapterProvider {
    String type();

    SourceAdapter create(OfferSourcesProperties.SourceConfig config);
}
