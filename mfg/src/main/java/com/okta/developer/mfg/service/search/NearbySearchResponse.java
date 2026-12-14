package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.repository.OfferSummary;
import java.util.List;

/**
 * One nearby search result, split into the two groups the client renders under separate headings.
 *
 * <p>The groups are not interleaved on purpose: distance is only meaningful for {@code nearby}, so merging them
 * would either fabricate a distance for an online-only offer or force the client to re-sort a list whose order means
 * two different things. Both groups carry the same offer schema; the grouping, not the shape, differs.
 *
 * <p>{@code centreLatitude}, {@code centreLongitude} and {@code radiusMetres} echo the values the search actually
 * ran with - after defaults and clamps - so a client can label the results without re-deriving them.
 */
public record NearbySearchResponse(
    List<OfferSummary> nearby,
    List<OfferSummary> online,
    double centreLatitude,
    double centreLongitude,
    int radiusMetres
) {}
