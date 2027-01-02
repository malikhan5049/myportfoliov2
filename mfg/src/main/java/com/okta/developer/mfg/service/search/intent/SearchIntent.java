package com.okta.developer.mfg.service.search.intent;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import java.math.BigDecimal;
import java.util.Set;

/**
 * A deterministic (or model-refined) interpretation of a natural-language offer search phrase.
 *
 * <p>Every field is optional except {@code categories}, which is never null (empty when no category synonym was
 * recognised). {@code latitude}/{@code longitude} are set together when the phrase names a city or an explicit
 * coordinate pair. {@code radiusMetres} is only set when the phrase explicitly asks for a radius. {@code countryCode}
 * is the market implied by a recognised city (currently {@code SA}) or left null when unspecified.
 */
public record SearchIntent(
    Set<OfferCategory> categories,
    String keywords,
    Double latitude,
    Double longitude,
    Integer radiusMetres,
    BigDecimal minPrice,
    BigDecimal maxPrice,
    String countryCode
) {
    public SearchIntent {
        categories = categories == null ? Set.of() : Set.copyOf(categories);
    }
}
