package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.time.Clock;

/**
 * Adapter for the 3orod.today KSA offers RSS feed: one publication-level in-store offer per feed item, grocery
 * category by default and merchant/city resolved from title, categories and description.
 */
public class OroodTodayRssAdapter extends AbstractRssOfferAdapter {

    public static final String SOURCE_ID = "OROOD_TODAY";
    public static final String DISPLAY_NAME = "3orod.today KSA Offers";
    public static final String DEFAULT_ATTRIBUTION_URL = "https://www.3orod.today/";
    public static final int DEFAULT_PRIORITY = 60;

    public OroodTodayRssAdapter(SourceConfig config, FeedHttpClient http, CityRegistry cities, Clock clock) {
        super(
            config,
            http,
            cities,
            clock,
            SOURCE_ID,
            DISPLAY_NAME,
            DEFAULT_ATTRIBUTION_URL,
            DEFAULT_PRIORITY,
            OfferCategory.GROCERY,
            false
        );
    }
}
