package com.okta.developer.mfg.service.weekend;

import com.okta.developer.mfg.repository.WeekendOfferWindow;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Pure evaluator of {@code offer_window} overlap with a requested weekend window.
 *
 * <p>An offer with no window rows is valid across the requested window (consistent with the serving
 * {@code EXPIRY_FILTER}'s no-window rule). Otherwise at least one window must overlap {@code [windowStart, windowEnd)}:
 * its valid-from/valid-to date range (inclusive) must include a candidate day, its day-of-week list (blank = all days)
 * must match that day, and its local start/end time interval (start defaults to midnight, null end means end of day,
 * end not after start is invalid) must intersect the requested window. Window wall times are interpreted in the
 * window's timezone, defaulting to {@code Asia/Riyadh} exactly like {@code TimingRules}.
 */
public final class WeekendWindowEvaluator {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Riyadh");
    private static final int MAX_DAYS = 370;

    private WeekendWindowEvaluator() {}

    public static boolean isValidForWindow(List<WeekendOfferWindow> windows, Instant windowStart, Instant windowEnd) {
        if (windows == null || windows.isEmpty()) {
            return true;
        }
        for (WeekendOfferWindow window : windows) {
            if (overlaps(window, windowStart, windowEnd)) {
                return true;
            }
        }
        return false;
    }

    static boolean overlaps(WeekendOfferWindow window, Instant windowStart, Instant windowEnd) {
        if (window == null || windowStart == null || windowEnd == null || !windowStart.isBefore(windowEnd)) {
            return false;
        }
        ZoneId zone = zoneOf(window.timezone());
        LocalDate startDate = LocalDate.ofInstant(windowStart, zone);
        LocalDate endDate = LocalDate.ofInstant(windowEnd.minusNanos(1), zone);
        if (window.validFrom() != null && window.validFrom().isAfter(startDate)) {
            startDate = window.validFrom();
        }
        if (window.validTo() != null && window.validTo().isBefore(endDate)) {
            endDate = window.validTo();
        }
        if (startDate.isAfter(endDate)) {
            return false;
        }
        LocalTime start = window.startTime() == null ? LocalTime.MIDNIGHT : window.startTime();
        LocalTime end = window.endTime();
        if (end != null && !end.isAfter(start)) {
            return false;
        }
        LocalDate day = startDate;
        int guard = 0;
        while (!day.isAfter(endDate) && guard++ < MAX_DAYS) {
            if (matchesDay(window.daysOfWeek(), day.getDayOfWeek())) {
                Instant from = day.atTime(start).atZone(zone).toInstant();
                Instant to = end == null
                    ? day.plusDays(1).atStartOfDay(zone).toInstant()
                    : day.atTime(end).atZone(zone).toInstant();
                if (from.isBefore(windowEnd) && to.isAfter(windowStart)) {
                    return true;
                }
            }
            day = day.plusDays(1);
        }
        return false;
    }

    private static boolean matchesDay(String daysOfWeek, DayOfWeek day) {
        if (daysOfWeek == null || daysOfWeek.isBlank()) {
            return true;
        }
        String token = day.name().substring(0, 3);
        for (String part : daysOfWeek.split("[,\\s|]+")) {
            if (!part.isBlank() && part.trim().equalsIgnoreCase(token)) {
                return true;
            }
        }
        return false;
    }

    private static ZoneId zoneOf(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return DEFAULT_ZONE;
        }
        try {
            return ZoneId.of(timezone.trim());
        } catch (DateTimeException e) {
            return DEFAULT_ZONE;
        }
    }
}
