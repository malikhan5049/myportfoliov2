package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.BusinessPlace;
import java.util.List;
import java.util.Map;

/**
 * The request-scoped inputs of nearby offer matching: the user point, the search radius, the resolved country,
 * the nearby business places and the city resolutions keyed by city key.
 */
public record MatchContext(
    double latitude,
    double longitude,
    int radiusMetres,
    String resolvedCountry,
    List<BusinessPlace> places,
    Map<String, CityResolver.CityResolution> cityResolutions
) {}
