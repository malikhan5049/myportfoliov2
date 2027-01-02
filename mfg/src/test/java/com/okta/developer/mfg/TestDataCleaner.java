package com.okta.developer.mfg;

import java.util.List;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Empties the feature's tables so one integration class never inherits another class's rows.
 *
 * <p>{@link IntegrationTest} neither rolls back nor resets anything, and {@code DatabaseTestcontainer} declares
 * {@code withReuse(true)}, so the container keeps whatever the previous run left behind. Every class in the run
 * cleans only what it created, which is not enough: the generated suites insert their fixtures with fixed
 * natural keys ({@code ux_merchant__slug} over {@code DEFAULT_SLUG} / {@code UPDATED_SLUG}), so a single leftover
 * merchant makes every later insert fail, while the importer suites leave reference data and offers behind.
 *
 * <p>The delete order is the foreign-key order, read from the constraint changelogs - a table appears only after
 * every table it points at. {@code taxonomy_term} is migration-seeded reference data (the v1 taxonomy catalogue),
 * not test-created data, so it is deliberately not purged; only the test-created {@code offer_taxonomy_term} rows
 * are. There are twenty-five foreign keys in {@code src/main/resources/config/liquibase/changelog}:
 *
 * <ul>
 *   <li>{@code offer_taxonomy_term} -> {@code offer}, {@code taxonomy_term}</li>
 *   <li>{@code taxonomy_term} -> {@code taxonomy_term} (self, {@code parent_code}) - not purged</li>
 *   <li>{@code offer_brand} -> {@code offer}, {@code brand_registry}</li>
 *   <li>{@code offer_match_term} -> {@code offer}</li>
 *   <li>{@code brand_alias} -> {@code brand_registry}</li>
 *   <li>{@code business_place} -> {@code branch}, {@code brand_registry}</li>
 *   <li>{@code merchant} -> {@code brand_registry}</li>
 *   <li>{@code savings_event} -> {@code commitment_item}, {@code offer}</li>
 *   <li>{@code commitment_item} -> {@code commitment}, {@code offer}</li>
 *   <li>{@code offer_status_history} -> {@code offer}</li>
 *   <li>{@code offer_window}, {@code eligibility_rule} -> {@code offer}</li>
 *   <li>{@code eligibility_rule} -> {@code card_product}, {@code membership_programme}</li>
 *   <li>{@code preference_signal} -> {@code merchant}</li>
 *   <li>{@code user_card} -> {@code card_product}</li>
 *   <li>{@code offer} -> {@code merchant}, {@code branch}</li>
 *   <li>{@code branch} -> {@code merchant}</li>
 *   <li>{@code import_rejected_row} -> {@code import_run}</li>
 * </ul>
 *
 * <p>{@code commitment}, {@code budget_envelope}, {@code usage_event}, {@code sale_season}, {@code card_product},
 * {@code membership_programme}, {@code nearby_grid_cell} and {@code city_boundary} carry no foreign key of their own,
 * so only the referencing tables constrain their position. Nothing outside this list is touched: the application's
 * own {@code jhi_*} tables, the migration-seeded {@code taxonomy_term} catalogue and any unrelated schema stay as
 * they are.
 */
@Component
public class TestDataCleaner {

    /** Children first. Every entry precedes the tables it references - see the class comment for the edges. */
    private static final List<String> PURGE_ORDER = List.of(
        "anonymous_key",
        "savings_event",
        "commitment_item",
        "commitment",
        "offer_window",
        "eligibility_rule",
        "preference_signal",
        "user_card",
        "affiliate_click",
        "offer_status_history",
        "offer_taxonomy_term",
        "offer_brand",
        "offer_match_term",
        "offer",
        "business_place",
        "branch",
        "merchant",
        "brand_alias",
        "brand_registry",
        "card_product",
        "membership_programme",
        "budget_envelope",
        "usage_event",
        "sale_season",
        "import_rejected_row",
        "import_run",
        "nearby_grid_cell",
        "city_boundary"
    );

    private static final String DELETE = "DELETE FROM ";

    private final DatabaseClient db;

    public TestDataCleaner(DatabaseClient db) {
        this.db = db;
    }

    /**
     * Deletes every row of the tables in {@link #PURGE_ORDER}, sequentially and in that order, because PostgreSQL
     * checks each foreign key as the statement runs. Table names are compile-time constants, so nothing from a
     * caller - user or fixture - is ever concatenated into the statement.
     */
    public Mono<Void> purgeAll() {
        return Flux.fromIterable(PURGE_ORDER)
            .concatMap(table ->
                db
                    .sql(DELETE + table)
                    .fetch()
                    .rowsUpdated()
            )
            .then();
    }
}
