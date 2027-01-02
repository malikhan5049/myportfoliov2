package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import java.time.Clock;
import org.springframework.stereotype.Component;

/**
 * Provides {@link OroodTodayRssAdapter} instances for configured sources of type {@code oroodtoday}.
 */
@Component
public class OroodTodayRssSourceProvider implements SourceAdapterProvider {

    public static final String TYPE = "oroodtoday";

    private final FeedHttpClient http;
    private final CityRegistry cities;
    private final Clock clock;

    public OroodTodayRssSourceProvider(FeedHttpClient http, CityRegistry cities, Clock clock) {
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
        return new OroodTodayRssAdapter(config, http, cities, clock);
    }
}
