package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.repository.AppliedFilters;
import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.OfferSummary;
import java.util.List;

/**
 * One nearby search result: the requested slice of the global ranked offer stream, split into the groups the client
 * renders under separate headings, plus pagination and market metadata.
 *
 * <p>The global stream is ranked, deduplicated and diversified once; the slice {@code [offset, offset + limit)} is
 * then partitioned into {@code nearby}, {@code online} and {@code unmatched}, each preserving the global order.
 * {@code total} is the deduplicated eligible stream size; {@code returned} is the size of this page;
 * {@code hasMore} is {@code offset + returned < total}; {@code nextOffset} is {@code offset + returned}.
 *
 * <p>{@code centreLatitude}, {@code centreLongitude} and {@code radiusMetres} echo the values the search actually
 * ran with - after defaults and clamps - so a client can label the results without re-deriving them.
 */
public record NearbySearchResponse(
    List<OfferSummary> nearby,
    List<OfferSummary> online,
    List<OfferSummary> unmatched,
    double centreLatitude,
    double centreLongitude,
    int radiusMetres,
    int total,
    int returned,
    boolean hasMore,
    int nextOffset,
    boolean marketResolved,
    String resolvedCountry,
    int taxonomyVersion,
    AppliedFilters applied,
    FacetCounts facets
) {}
