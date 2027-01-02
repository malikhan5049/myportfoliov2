package com.okta.developer.mfg.service.search.intent;

import com.okta.developer.mfg.service.search.NearbySearchResponse;

/**
 * Result of a natural-language offer search: the original query text, the resolved intent actually searched with and
 * the nearby search response.
 */
public record OfferSearchIntentResponse(String query, SearchIntent intent, NearbySearchResponse results) {}
