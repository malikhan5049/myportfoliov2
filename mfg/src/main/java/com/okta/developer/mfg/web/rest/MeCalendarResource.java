package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.calendar.CalendarMonthView;
import com.okta.developer.mfg.service.calendar.CalendarService;
import com.okta.developer.mfg.service.identity.IdentityService;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * The identity-scoped calendar month endpoint. {@code month} is {@code YYYY-MM} and defaults to the current
 * {@code Asia/Riyadh} month. {@code lat}/{@code lon} are required and must be inside the globe; {@code radius}
 * defaults to 50 km and is clamped into 1-50 km, a negative radius is a 400. Missing identity is a 401 via
 * {@link IdentityService}; identity is resolved before parameter validation so an unauthenticated request is always
 * rejected first.
 */
@RestController
@RequestMapping("/api/me/calendar")
public class MeCalendarResource {

    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");
    private static final int MIN_RADIUS_METRES = 1_000;
    private static final int MAX_RADIUS_METRES = 50_000;

    private final IdentityService identityService;
    private final CalendarService calendarService;
    private final Clock clock;

    public MeCalendarResource(IdentityService identityService, CalendarService calendarService, Clock clock) {
        this.identityService = identityService;
        this.calendarService = calendarService;
        this.clock = clock;
    }

    @GetMapping
    public Mono<CalendarMonthView> calendar(
        ServerWebExchange exchange,
        @RequestParam(name = "month", required = false) String month,
        @RequestParam(name = "lat", required = false) Double lat,
        @RequestParam(name = "lon", required = false) Double lon,
        @RequestParam(name = "radius", required = false, defaultValue = "50000") int radius
    ) {
        return identityService.resolveUserKey(exchange).flatMap(userKey -> {
            YearMonth requestedMonth = parseMonth(month);
            double latitude = require(lat, "lat");
            double longitude = require(lon, "lon");
            if (latitude < -90.0 || latitude > 90.0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lat out of range");
            }
            if (longitude < -180.0 || longitude > 180.0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lon out of range");
            }
            if (radius < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "radius must not be negative");
            }
            int clampedRadius = Math.max(MIN_RADIUS_METRES, Math.min(MAX_RADIUS_METRES, radius));
            return calendarService.monthView(userKey, requestedMonth, latitude, longitude, clampedRadius);
        });
    }

    private YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.from(clock.instant().atZone(RIYADH));
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "month must be YYYY-MM");
        }
    }

    private static double require(Double value, String field) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return value;
    }
}
