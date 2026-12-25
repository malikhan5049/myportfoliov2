package com.okta.developer.mfg.repository;

import java.time.LocalDate;
import java.util.List;

/**
 * One calendar month query: the month range as {@code [fromDate, toDate)} - {@code fromDate} inclusive and
 * {@code toDate} exclusive (the first day of the next month) - the caller's location and radius, and the card
 * product ids the caller holds. Null card ids are normalised to an empty list so the persistence layer can test
 * emptiness instead of null.
 */
public record CalendarQuery(
    LocalDate fromDate,
    LocalDate toDate,
    double latitude,
    double longitude,
    int radiusMetres,
    List<Long> cardProductIds
) {
    public CalendarQuery {
        cardProductIds = cardProductIds == null ? List.of() : List.copyOf(cardProductIds);
    }
}
