package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Proves PostGIS computes known geographic distances and the planner can use the branch GiST index.
 *
 * <p>The {@code branch} table has no {@code branch_key} column, so the fixture key is stored in
 * {@code place_id} and every query is scoped to the unique test merchant's id. Rows are removed
 * after each test because the reused Testcontainer is shared with the rest of the integration suite.
 */
@IntegrationTest
class PostgisSpatialFunctionalIT {

    private static final String MERCHANT_SLUG = "postgis-it-merchant";
    private static final String NEAR_NORTH = "postgis-it-near-north";
    private static final String NEAR_EAST = "postgis-it-near-east";
    private static final String FAR = "postgis-it-far";
    private static final String VERY_FAR = "postgis-it-very-far";
    private static final List<String> FIXTURE_KEYS = List.of(NEAR_NORTH, NEAR_EAST, FAR, VERY_FAR);

    private static final double CENTRE_LAT = 24.7136;
    private static final double CENTRE_LON = 46.6753;

    @Autowired
    DatabaseClient db;

    private Long merchantId;

    @BeforeEach
    void insertFixtures() {
        deleteFixtures();
        merchantId = db
            .sql("INSERT INTO merchant (name_en, slug, category) VALUES (:name, :slug, :category) RETURNING id")
            .bind("name", "PostGIS IT Merchant")
            .bind("slug", MERCHANT_SLUG)
            .bind("category", "DINING")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        insertBranch(NEAR_NORTH, 24.7170, 46.6753);
        insertBranch(NEAR_EAST, 24.7136, 46.6850);
        insertBranch(FAR, 24.8000, 46.6753);
        insertBranch(VERY_FAR, 25.0000, 46.6753);
    }

    @AfterEach
    void deleteFixtures() {
        db
            .sql("DELETE FROM branch WHERE place_id IN (:key1, :key2, :key3, :key4)")
            .bind("key1", FIXTURE_KEYS.get(0))
            .bind("key2", FIXTURE_KEYS.get(1))
            .bind("key3", FIXTURE_KEYS.get(2))
            .bind("key4", FIXTURE_KEYS.get(3))
            .fetch()
            .rowsUpdated()
            .block();
        db
            .sql("DELETE FROM merchant WHERE slug = :slug")
            .bind("slug", MERCHANT_SLUG)
            .fetch()
            .rowsUpdated()
            .block();
    }

    private void insertBranch(String key, double latitude, double longitude) {
        db
            .sql(
                "INSERT INTO branch (address_en, city, latitude, longitude, place_id, merchant_id) " +
                    "VALUES (:address, :city, :latitude, :longitude, :placeId, :merchantId)"
            )
            .bind("address", "PostGIS IT address " + key)
            .bind("city", "Riyadh")
            .bind("latitude", latitude)
            .bind("longitude", longitude)
            .bind("placeId", key)
            .bind("merchantId", merchantId)
            .fetch()
            .rowsUpdated()
            .block();
    }

    @Test
    void stdwithin_returns_exact_known_distance_set() {
        assertThat(branchKeysWithin(5000)).containsExactlyInAnyOrder(NEAR_NORTH, NEAR_EAST);
        assertThat(branchKeysWithin(10000)).containsExactlyInAnyOrder(NEAR_NORTH, NEAR_EAST, FAR).doesNotContain(VERY_FAR);

        Double nearNorthMetres = db
            .sql(
                "SELECT ST_Distance(" +
                    "ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography, " +
                    "ST_SetSRID(ST_MakePoint(46.6753, 24.7136), 4326)::geography) " +
                    "FROM branch WHERE place_id = :key"
            )
            .bind("key", NEAR_NORTH)
            .map((row, md) -> row.get(0, Double.class))
            .one()
            .block();
        assertThat(nearNorthMetres).isBetween(360.0, 400.0);
    }

    private List<String> branchKeysWithin(double radiusMetres) {
        List<String> keys = db
            .sql(
                "SELECT place_id AS branch_key FROM branch WHERE merchant_id = :merchantId " +
                    "AND ST_DWithin(" +
                    "ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography, " +
                    "ST_SetSRID(ST_MakePoint(46.6753, 24.7136), 4326)::geography, :radius)"
            )
            .bind("merchantId", merchantId)
            .bind("radius", radiusMetres)
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        return keys;
    }

    @Test
    void gist_index_is_used_for_the_bounding_box_prefilter() {
        String plan =
            "EXPLAIN (COSTS OFF) SELECT place_id FROM branch " +
            "WHERE ST_SetSRID(ST_MakePoint(longitude, latitude), 4326) " +
            "&& ST_MakeEnvelope(46.5, 24.6, 46.8, 24.8, 4326)";
        String planText = db.inConnectionMany(connection ->
            Mono.from(connection.createStatement("SET enable_seqscan = off").execute())
                .thenMany(Flux.from(connection.createStatement(plan).execute()))
                .flatMap(result -> Flux.from(result.map((row, md) -> row.get(0, String.class))))
                .concatWith(
                    Mono.from(connection.createStatement("RESET enable_seqscan").execute()).thenMany(Flux.empty())
                )
        )
            .collectList()
            .map(lines -> String.join("\n", lines))
            .block();

        assertThat(planText).contains("idx_branch__location_gist");
    }
}
