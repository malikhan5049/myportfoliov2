package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapter for the saudicaroffers.com KSA RSS feed: one publication-level in-store automotive offer per feed item.
 * The merchant is taken from the first non-blank category, or derived from the title prefix before {@code Offer} or
 * {@code in} when no category is present.
 */
public class SaudiCarOffersRssAdapter extends AbstractRssOfferAdapter {

    public static final String SOURCE_ID = "SAUDI_CAR_OFFERS";
    public static final String DISPLAY_NAME = "Saudi Car Offers RSS";
    public static final String DEFAULT_ATTRIBUTION_URL = "https://saudicaroffers.com/";
    public static final int DEFAULT_PRIORITY = 70;

    private static final Pattern TITLE_MARKER = Pattern.compile("(?i)\\s+(?:offer|in)\\b");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    public SaudiCarOffersRssAdapter(SourceConfig config, FeedHttpClient http, CityRegistry cities, Clock clock) {
        super(
            config,
            http,
            cities,
            clock,
            SOURCE_ID,
            DISPLAY_NAME,
            DEFAULT_ATTRIBUTION_URL,
            DEFAULT_PRIORITY,
            OfferCategory.AUTOMOTIVE,
            true
        );
    }

    @Override
    protected Merchant extractMerchant(RssItem item, String plainTitle, List<String> categories) {
        if (categories != null) {
            for (String category : categories) {
                if (category != null && !category.isBlank()) {
                    Merchant fromCategory = merchant(category.trim());
                    if (fromCategory != null) {
                        return fromCategory;
                    }
                }
            }
        }
        String title = plainTitle == null ? "" : plainTitle.trim();
        if (!title.isEmpty()) {
            Matcher matcher = TITLE_MARKER.matcher(title);
            String prefix = matcher.find() ? title.substring(0, matcher.start()).trim() : title;
            if (!prefix.isEmpty()) {
                List<String> words = new ArrayList<>(List.of(WHITESPACE.split(prefix)));
                while (!words.isEmpty() && containsDigit(words.get(words.size() - 1))) {
                    words.remove(words.size() - 1);
                }
                if (!words.isEmpty()) {
                    Merchant fromTitle = merchant(String.join(" ", words).trim());
                    if (fromTitle != null) {
                        return fromTitle;
                    }
                }
            }
        }
        return super.extractMerchant(item, plainTitle, categories);
    }

    private static Merchant merchant(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String slug = OfferSourceSupport.slug(name);
        if (slug == null || slug.isBlank()) {
            return null;
        }
        String truncated = OfferSourceSupport.truncate(name, MERCHANT_MAX);
        return new Merchant(slug, truncated, truncated);
    }

    private static boolean containsDigit(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isDigit(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
