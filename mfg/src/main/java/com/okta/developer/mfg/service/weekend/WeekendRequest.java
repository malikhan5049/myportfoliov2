package com.okta.developer.mfg.service.weekend;

import java.math.BigDecimal;
import java.util.List;

/**
 * Raw query inputs for the weekend family mode endpoint. Every field except latitude and longitude is optional; the
 * service validates ranges, parses windows, categories and age bands, and applies the documented defaults and clamps.
 */
public record WeekendRequest(
    Double latitude,
    Double longitude,
    Integer radiusKm,
    String windowStart,
    String windowEnd,
    List<String> categories,
    Integer planCount,
    Integer stopsPerPlan,
    BigDecimal budget,
    Integer familySize,
    List<String> kidsAgeBands
) {}
