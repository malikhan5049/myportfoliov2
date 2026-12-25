package com.okta.developer.mfg.service.calendar;

import java.time.LocalDate;
import java.time.LocalTime;

/** One calendar occurrence of an offer window on a calendar date. */
public record CalendarOccurrenceView(LocalDate date, LocalTime startTime, LocalTime endTime) {}
