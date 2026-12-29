package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.OfferMatch;

/**
 * The result of matching one offer to a request context. {@code eligible} is false only when an explicit branch or
 * city restriction is not satisfied; otherwise a non-null match is always present, with a null anchor for
 * {@code KEYWORD} and {@code NONE} outcomes.
 */
public record OfferMatchOutcome(boolean eligible, OfferMatch match, String anchorType, Double distanceMetres) {}
