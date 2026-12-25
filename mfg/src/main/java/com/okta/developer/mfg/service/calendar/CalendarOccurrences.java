package com.okta.developer.mfg.service.calendar;

import com.okta.developer.mfg.repository.CalendarWindowRow;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Pure expansion of one offer window over one calendar month. Dates are the window's date range clamped to the
 * month (null bounds mean the month bound), filtered by the weekday tokens {@code MON..SUN} when {@code daysOfWeek}
 * is present; times are carried verbatim, including nulls.
 */
public final class CalendarOccurrences {

    private static final Comparator<CalendarOccurrenceView> ORDER = Comparator.comparing(CalendarOccurrenceView::date)
        .thenComparing(CalendarOccurrenceView::startTime, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparing(CalendarOccurrenceView::endTime, Comparator.nullsFirst(Comparator.naturalOrder()));

    private CalendarOccurrences() {}

    public static List<CalendarOccurrenceView> occurrencesFor(CalendarWindowRow window, YearMonth month) {
        if (window == null || month == null) {
            return List.of();
        }
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.atEndOfMonth();
        LocalDate start = window.validFrom() != null && window.validFrom().isAfter(monthStart) ? window.validFrom() : monthStart;
        LocalDate end = window.validTo() != null && window.validTo().isBefore(monthEnd) ? window.validTo() : monthEnd;
        if (start.isAfter(end)) {
            return List.of();
        }
        Set<DayOfWeek> days = parseDays(window.daysOfWeek());
        List<CalendarOccurrenceView> occurrences = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            if (days != null && !days.contains(date.getDayOfWeek())) {
                continue;
            }
            occurrences.add(new CalendarOccurrenceView(date, window.startTime(), window.endTime()));
        }
        occurrences.sort(ORDER);
        return List.copyOf(occurrences);
    }

    static Comparator<CalendarOccurrenceView> order() {
        return ORDER;
    }

    /** Null for a blank token list (every day), otherwise the recognised weekday set. */
    private static Set<DayOfWeek> parseDays(String daysOfWeek) {
        if (daysOfWeek == null || daysOfWeek.isBlank()) {
            return null;
        }
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String token : daysOfWeek.split("[,\\s|]+")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            for (DayOfWeek day : DayOfWeek.values()) {
                if (day.name().substring(0, 3).equalsIgnoreCase(trimmed)) {
                    days.add(day);
                }
            }
        }
        return days;
    }
}
