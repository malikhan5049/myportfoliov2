package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.time.Clock;

/**
 * Adapter for the saudi-offers.net KSA offers RSS feed: one publication-level in-store offer per feed item,
 * grocery category by default and merchant/city resolved from title, categories and description.
 */
public class SaudiOffersRssAdapter extends AbstractRssOfferAdapter {

    public static final String SOURCE_ID = "SAUDI_OFFERS";
    public static final String DISPLAY_NAME = "Saudi Offers RSS";
    public static final String DEFAULT_ATTRIBUTION_URL = "https://saudi-offers.net/";
    public static final int DEFAULT_PRIORITY = 65;

    public SaudiOffersRssAdapter(SourceConfig config, FeedHttpClient http, CityRegistry cities, Clock clock) {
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
