package com.okta.developer.mfg.repository;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One {@code offer_window} row of a calendar offer, with date bounds already cast to calendar dates.
 */
public record CalendarWindowRow(
    Long offerId,
    Long id,
    LocalDate validFrom,
    LocalDate validTo,
    String daysOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    String timezone
) {}
