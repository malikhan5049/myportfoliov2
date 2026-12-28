package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties;
import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Builds the configured, enabled offer source adapters from {@code mfg.sources.<sourceId>}. Providers are indexed by
 * their {@link SourceAdapterProvider#type()} and the configured sources are visited in declaration order, so the
 * lifecycle pass runs sources in a stable order. A disabled source, an unknown type or a provider that fails to
 * create its adapter is logged and skipped rather than failing the whole pass.
 */
@Component
public class SourceAdapterFactory {

    private static final Logger LOG = LoggerFactory.getLogger(SourceAdapterFactory.class);

    private final OfferSourcesProperties properties;
    private final Map<String, SourceAdapterProvider> providersByType;

    public SourceAdapterFactory(OfferSourcesProperties properties, List<SourceAdapterProvider> providers) {
        this.properties = properties;
        this.providersByType = new LinkedHashMap<>();
        if (providers != null) {
            for (SourceAdapterProvider provider : providers) {
                providersByType.put(provider.type(), provider);
            }
        }
    }

    /** Instantiates one adapter per enabled configured source, in configuration order. */
    public List<SourceAdapter> enabledAdapters() {
        List<SourceAdapter> adapters = new ArrayList<>();
        for (Map.Entry<String, SourceConfig> entry : properties.getSources().entrySet()) {
            String sourceId = entry.getKey();
            SourceConfig config = entry.getValue();
            if (config == null || !config.isEnabled()) {
                continue;
            }
            String type = config.getType() == null ? sourceId : config.getType();
            SourceAdapterProvider provider = providersByType.get(type);
            if (provider == null) {
                LOG.warn("offer sources: unknown adapter type '{}' for source '{}', skipping", type, sourceId);
                continue;
            }
            try {
                SourceAdapter adapter = provider.create(config);
                if (adapter == null) {
                    LOG.warn("offer sources: provider '{}' returned no adapter for source '{}', skipping", type, sourceId);
                    continue;
                }
                adapters.add(adapter);
            } catch (Exception error) {
                LOG.warn("offer sources: could not create adapter for source '{}' of type '{}', skipping", sourceId, type, error);
            }
        }
        return adapters;
    }
}
