package com.okta.developer.mfg.repository;

import java.time.Instant;

/** One cached nearby provider grid cell and its freshness window. */
public record NearbyGridCell(
    int gridX,
    int gridY,
    String provider,
    String status,
    Instant fetchedAt,
    Instant expiresAt,
    int resultCount,
    String lastErrorCode
) {}
