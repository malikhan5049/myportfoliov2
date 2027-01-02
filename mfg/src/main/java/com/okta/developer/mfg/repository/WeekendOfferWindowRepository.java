package com.okta.developer.mfg.repository;

import io.r2dbc.spi.Row;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

/**
 * Batch read of {@code offer_window} rows by offer id for the weekend-plan generator. The SQL lives in the repository
 * package because persistence owns its query contracts; the pure window evaluator lives in {@code service.weekend}
 * and never queries the database itself.
 *
 * <p>{@code valid_from}/{@code valid_to} are {@code timestamp without time zone} columns holding the UTC wall clock,
 * so the query casts them to {@code date} exactly like {@link OfferDetailRepository} does. Offers with no rows in the
 * result have no window restriction and are treated as valid across the requested window.
 */
@Repository
public class WeekendOfferWindowRepository {

    private static final String WINDOWS_BY_OFFERS_SQL = """
        SELECT offer_id,
               valid_from::date AS valid_from,
               valid_to::date AS valid_to,
               days_of_week,
               start_time,
               end_time,
               timezone
        FROM offer_window
        WHERE offer_id = ANY(string_to_array(:offer_ids, ',')::bigint[])
        ORDER BY offer_id, id
        """;

    private final DatabaseClient db;

    public WeekendOfferWindowRepository(DatabaseClient db) {
        this.db = db;
    }

    /**
     * Returns every window row for the given offer ids grouped by offer id. A null or empty id collection returns an
     * empty map without touching the database.
     */
    public Mono<Map<Long, List<WeekendOfferWindow>>> findByOfferIds(Collection<Long> offerIds) {
        if (offerIds == null) {
            return Mono.just(Map.of());
        }
        List<Long> ids = offerIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
        if (ids.isEmpty()) {
            return Mono.just(Map.of());
        }
        String joined = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        return db
            .sql(WINDOWS_BY_OFFERS_SQL)
            .bind("offer_ids", joined)
            .map((row, metadata) -> window(row))
            .all()
            .collectList()
            .map(windowRows -> {
                Map<Long, List<WeekendOfferWindow>> grouped = new LinkedHashMap<>();
                for (WeekendOfferWindow window : windowRows) {
                    grouped.computeIfAbsent(window.offerId(), key -> new ArrayList<>()).add(window);
                }
                Map<Long, List<WeekendOfferWindow>> immutable = new LinkedHashMap<>();
                grouped.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
                return Map.copyOf(immutable);
            });
    }

    private static WeekendOfferWindow window(Row row) {
        return new WeekendOfferWindow(
            row.get("offer_id", Long.class),
            row.get("valid_from", LocalDate.class),
            row.get("valid_to", LocalDate.class),
            row.get("days_of_week", String.class),
            row.get("start_time", LocalTime.class),
            row.get("end_time", LocalTime.class),
            row.get("timezone", String.class)
        );
    }
}
