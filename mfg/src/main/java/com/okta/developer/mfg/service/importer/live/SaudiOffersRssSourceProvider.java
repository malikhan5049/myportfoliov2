package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import java.time.Clock;
import org.springframework.stereotype.Component;

/**
 * Provides {@link SaudiOffersRssAdapter} instances for configured sources of type {@code saudioffers}.
 */
@Component
public class SaudiOffersRssSourceProvider implements SourceAdapterProvider {

    public static final String TYPE = "saudioffers";

    private final FeedHttpClient http;
    private final CityRegistry cities;
    private final Clock clock;

    public SaudiOffersRssSourceProvider(FeedHttpClient http, CityRegistry cities, Clock clock) {
        this.http = http;
        this.cities = cities == null ? CityRegistry.load() : cities;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public SourceAdapter create(SourceConfig config) {
        return new SaudiOffersRssAdapter(config, http, cities, clock);
    }
}
