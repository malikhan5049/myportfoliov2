package com.okta.developer.mfg.repository;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One {@code offer_window} row belonging to an offer, read for weekend-plan window evaluation. Valid-from/valid-to are
 * the naive UTC wall-clock dates stored in the database (cast to {@code date}); day of week, time range and timezone
 * are the optional recurrence restrictions of that window.
 */
public record WeekendOfferWindow(
    Long offerId,
    LocalDate validFrom,
    LocalDate validTo,
    String daysOfWeek,
    LocalTime startTime,
    LocalTime endTime,
    String timezone
) {}
