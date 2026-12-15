package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;

/**
 * One nearby search: its centre, its radius and the optional eligibility filters. A null filter is not bound at
 * all - the SQL fragment is only appended when its parameter is present, so no null is ever sent to the database.
 *
 * <p>It lives in the persistence package because the spatial query owns its vocabulary: the ArchUnit layering rule
 * allows repository to use repository and service to use repository, but never repository to use service.
 */
public record NearbyQuery(
    double latitude,
    double longitude,
    int radiusMetres,
    EligibilityKind eligibilityKind,
    Long cardProductId,
    int limit
) {}
