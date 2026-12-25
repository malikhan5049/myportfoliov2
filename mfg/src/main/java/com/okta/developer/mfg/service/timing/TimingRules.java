package com.okta.developer.mfg.service.timing;

import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.repository.OfferWindowView;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Pure calendar-first timing evaluator: applicable sourced sale seasons first, then offer-window recurrence,
 * otherwise unknown. All day and wall-time interpretation is in {@code Asia/Riyadh}; windows may override the zone.
 */
@Component
public class TimingRules {

    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");
    private static final String KSA = "KSA";
    private static final int MAX_LOOKAHEAD_DAYS = 366;

    private static final Comparator<SaleSeason> SEASON_ORDER = Comparator.comparing(SaleSeason::getStartDate).thenComparing(
        SaleSeason::getKey,
        Comparator.nullsLast(String::compareTo)
    );

    public TimingAnswerView answer(Long offerId, String branchCity, List<OfferWindowView> windows, List<SaleSeason> seasons, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, RIYADH);
        List<SaleSeason> applicable = (seasons == null ? List.<SaleSeason>of() : seasons)
            .stream()
            .filter(season -> season != null && hasText(season.getSourceUrl()) && appliesToBranch(season, branchCity))
            .toList();

        Optional<SaleSeason> active = applicable
            .stream()
            .filter(season -> season.getStartDate() != null && season.getEndDate() != null)
            .filter(season -> !today.isBefore(season.getStartDate()) && !today.isAfter(season.getEndDate()))
            .min(SEASON_ORDER);
        if (active.isPresent()) {
            SaleSeason season = active.get();
            return new TimingAnswerView(
                offerId,
                TimingAnswer.BUY_NOW,
                null,
                TimingReasonCode.SALE_SEASON_ACTIVE,
                season.getKey(),
                season.getNameEn(),
                season.getNameAr(),
                confidenceOf(season),
                today
            );
        }

        Optional<SaleSeason> upcoming = applicable
            .stream()
            .filter(season -> season.getStartDate() != null && season.getStartDate().isAfter(today))
            .min(SEASON_ORDER);
        if (upcoming.isPresent()) {
            SaleSeason season = upcoming.get();
            return new TimingAnswerView(
                offerId,
                TimingAnswer.WAIT_UNTIL,
                season.getStartDate(),
                TimingReasonCode.SALE_SEASON_UPCOMING,
                season.getKey(),
                season.getNameEn(),
                season.getNameAr(),
                confidenceOf(season),
                today
            );
        }

        List<OfferWindowView> windowList = windows == null ? List.of() : windows;
        for (OfferWindowView window : windowList) {
            if (window != null && isWindowActiveAt(window, now)) {
                return windowAnswer(offerId, TimingAnswer.BUY_NOW, null, TimingReasonCode.OFFER_WINDOW_CURRENT, today);
            }
        }

        Optional<WindowStart> nextStart = earliestFutureStart(windowList, now);
        if (nextStart.isPresent()) {
            return windowAnswer(offerId, TimingAnswer.WAIT_UNTIL, nextStart.get().date(), TimingReasonCode.OFFER_WINDOW_NEXT, today);
        }

        return new TimingAnswerView(
            offerId,
            TimingAnswer.UNKNOWN,
            null,
            TimingReasonCode.NO_SIGNAL,
            null,
            null,
            null,
            OfferConfidence.LOW,
            today
        );
    }

    private static TimingAnswerView windowAnswer(
        Long offerId,
        TimingAnswer answer,
        LocalDate waitUntil,
        TimingReasonCode reasonCode,
        LocalDate evaluatedOn
    ) {
        return new TimingAnswerView(offerId, answer, waitUntil, reasonCode, null, null, null, OfferConfidence.HIGH, evaluatedOn);
    }

    private static OfferConfidence confidenceOf(SaleSeason season) {
        return season.getConfidence() == null ? OfferConfidence.MEDIUM : season.getConfidence();
    }

    private static boolean appliesToBranch(SaleSeason season, String branchCity) {
        String region = season.getRegion();
        if (!hasText(region) || region.trim().equalsIgnoreCase(KSA)) {
            return true;
        }
        return hasText(branchCity) && region.trim().equalsIgnoreCase(branchCity.trim());
    }

    private static boolean isWindowActiveAt(OfferWindowView window, Instant now) {
        ZoneId zone = zoneOf(window);
        LocalDate localDay = LocalDate.ofInstant(now, zone);
        if (!withinDateRange(window, localDay)) {
            return false;
        }
        if (!matchesDay(window.daysOfWeek(), localDay.getDayOfWeek())) {
            return false;
        }
        return matchesTimeAt(window, now, zone);
    }

    private static boolean withinDateRange(OfferWindowView window, LocalDate day) {
        if (window.validFrom() != null && day.isBefore(window.validFrom())) {
            return false;
        }
        return window.validTo() == null || !day.isAfter(window.validTo());
    }

    private static boolean matchesDay(String daysOfWeek, DayOfWeek day) {
        if (!hasText(daysOfWeek)) {
            return true;
        }
        String todayToken = day.name().substring(0, 3);
        for (String token : daysOfWeek.split("[,\\s|]+")) {
            if (!token.isBlank() && token.trim().equalsIgnoreCase(todayToken)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesTimeAt(OfferWindowView window, Instant now, ZoneId zone) {
        LocalTime start = window.startTime() == null ? LocalTime.MIDNIGHT : window.startTime();
        LocalTime end = window.endTime();
        if (end != null && !end.isAfter(start)) {
            return false;
        }
        LocalTime localTime = LocalTime.ofInstant(now, zone);
        if (localTime.isBefore(start)) {
            return false;
        }
        return end == null || localTime.isBefore(end);
    }

    private static Optional<WindowStart> earliestFutureStart(List<OfferWindowView> windows, Instant now) {
        WindowInstant best = null;
        for (OfferWindowView window : windows) {
            if (window == null) {
                continue;
            }
            LocalTime start = window.startTime() == null ? LocalTime.MIDNIGHT : window.startTime();
            LocalTime end = window.endTime();
            if (end != null && !end.isAfter(start)) {
                continue;
            }
            ZoneId zone = zoneOf(window);
            LocalDate windowToday = LocalDate.ofInstant(now, zone);
            LocalDate maxDate = windowToday.plusDays(MAX_LOOKAHEAD_DAYS);
            if (window.validTo() != null && window.validTo().isBefore(maxDate)) {
                maxDate = window.validTo();
            }
            for (LocalDate date = windowToday; !date.isAfter(maxDate); date = date.plusDays(1)) {
                if (!withinDateRange(window, date)) {
                    continue;
                }
                if (!matchesDay(window.daysOfWeek(), date.getDayOfWeek())) {
                    continue;
                }
                Instant startInstant = date.atTime(start).atZone(zone).toInstant();
                if (!startInstant.isAfter(now)) {
                    continue;
                }
                if (best == null || startInstant.isBefore(best.instant())) {
                    best = new WindowInstant(startInstant, date);
                }
                break;
            }
        }
        return Optional.ofNullable(best).map(windowInstant -> new WindowStart(windowInstant.date()));
    }

    private static ZoneId zoneOf(OfferWindowView window) {
        if (!hasText(window.timezone())) {
            return RIYADH;
        }
        try {
            return ZoneId.of(window.timezone().trim());
        } catch (DateTimeException e) {
            return RIYADH;
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record WindowStart(LocalDate date) {}

    private record WindowInstant(Instant instant, LocalDate date) {}
}
