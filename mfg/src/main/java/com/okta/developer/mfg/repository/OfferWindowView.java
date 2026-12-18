package com.okta.developer.mfg.repository;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One validity window of an offer, with the stored window bounds and optional day/time restrictions.
 */
public record OfferWindowView(
    Long id,
    LocalDate validFrom,
    LocalDate validTo,
    String daysOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    String timezone
) {}
