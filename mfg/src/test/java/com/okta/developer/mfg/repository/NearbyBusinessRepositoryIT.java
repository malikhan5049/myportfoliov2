package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.service.matching.NearbyGrid;
import com.okta.developer.mfg.util.BrandNormalizer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class NearbyBusinessRepositoryIT {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final String LULU_ARABIC = "\u0644\u0648\u0644\u0648";

    @Autowired
    NearbyBusinessRepository repository;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @BeforeEach
    void setUp() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void tearDown() {
        cleaner.purgeAll().block();
    }

    private void seedBrand(String brandKey, String nameEn, String categoryCode) {
        db.sql(
            "INSERT INTO brand_registry (brand_key, canonical_name_en, category_code, active) " +
                "VALUES (:brandKey, :nameEn, :categoryCode, true)"
        )
            .bind("brandKey", brandKey)
            .bind("nameEn", nameEn)
            .bind("categoryCode", categoryCode)
            .then()
            .block();
    }

    private Long insertMerchant(String slug, String nameEn, String nameAr, String website, String brandKey) {
        Long merchantId = Fixtures.insertMerchant(db, slug, nameEn, nameAr, "GROCERY", null, website, null, null);
        db.sql("UPDATE merchant SET brand_key = :brandKey WHERE id = :id").bind("brandKey", brandKey).bind("id", merchantId).then().block();
        return merchantId;
    }

    private BusinessPlace osmPlace(String osmType, long osmId, String nameEn, double latitude, double longitude) {
        return new BusinessPlace(
            null,
            null,
            osmType,
            osmId,
            nameEn,
            null,
            BrandNormalizer.normalize(nameEn),
            "lulu",
            "food_drink.grocery",
            "example.test",
            "Somewhere",
            "riyadh",
            latitude,
            longitude,
            "OSM",
            null
        );
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    @Test
    void returns_internal_branch_places_within_radius_with_brand_category_and_website_host() {
        seedBrand("lulu", "LuLu", "food_drink.grocery");
        Long merchantId = insertMerchant("nearby-lulu", "LuLu", LULU_ARABIC, "https://www.luluhypermarket.com/sa/en", "lulu");
        Long branchId = Fixtures.insertBranch(db, merchantId, "Riyadh", "Olaya Street", null, null, RIYADH_LAT, RIYADH_LON);

        List<BusinessPlace> places = repository.findInternalBranches(RIYADH_LAT, RIYADH_LON, 10_000).collectList().block();

        assertThat(places).hasSize(1);
        BusinessPlace place = places.get(0);
        assertThat(place.id()).isNull();
        assertThat(place.branchId()).isEqualTo(branchId);
        assertThat(place.osmType()).isNull();
        assertThat(place.osmId()).isNull();
        assertThat(place.nameEn()).isEqualTo("LuLu");
        assertThat(place.nameAr()).isEqualTo(LULU_ARABIC);
        assertThat(place.normalizedName()).isEqualTo("lulu");
        assertThat(place.brandKey()).isEqualTo("lulu");
        assertThat(place.categoryCode()).isEqualTo("food_drink.grocery");
        assertThat(place.websiteHost()).isEqualTo("luluhypermarket.com");
        assertThat(place.addressText()).isEqualTo("Olaya Street");
        assertThat(place.cityKey()).isNull();
        assertThat(place.latitude()).isEqualTo(RIYADH_LAT);
        assertThat(place.longitude()).isEqualTo(RIYADH_LON);
        assertThat(place.source()).isEqualTo("INTERNAL");
        assertThat(place.distanceMetres()).isCloseTo(0.0, within(1.0));
    }

    @Test
    void excludes_branches_outside_radius_and_uses_geography_4326() {
        seedBrand("lulu", "LuLu", "food_drink.grocery");
        Long merchantId = insertMerchant("nearby-lulu", "LuLu", LULU_ARABIC, null, "lulu");
        // About 22 km north of central Riyadh: outside 10 km, inside 50 km.
        Long farBranchId = Fixtures.insertBranch(db, merchantId, "Riyadh", "Northern Ring Road", null, null, RIYADH_LAT + 0.2, RIYADH_LON);

        assertThat(repository.findInternalBranches(RIYADH_LAT, RIYADH_LON, 10_000).collectList().block()).isEmpty();

        List<BusinessPlace> wide = repository.findInternalBranches(RIYADH_LAT, RIYADH_LON, 50_000).collectList().block();
        assertThat(wide).hasSize(1);
        assertThat(wide.get(0).branchId()).isEqualTo(farBranchId);
        assertThat(wide.get(0).distanceMetres()).isCloseTo(22_240.0, within(1_000.0));
    }

    @Test
    void upsert_osm_places_preserves_first_seen_at_and_updates_fields_on_conflict() {
        seedBrand("lulu", "LuLu", "food_drink.grocery");
        Instant firstSeen = Instant.parse("2026-12-29T08:00:00Z");
        Instant secondSeen = Instant.parse("2026-12-29T09:30:00Z");
        Instant expires = Instant.parse("2026-12-30T09:30:00Z");

        BusinessPlace first = new BusinessPlace(
            null,
            null,
            "N",
            9001L,
            "Old Bakery",
            null,
            BrandNormalizer.normalize("Old Bakery"),
            "lulu",
            "food_drink.grocery",
            "example.test",
            "First address",
            "riyadh",
            RIYADH_LAT,
            RIYADH_LON,
            "OSM",
            null
        );
        repository.upsertOsmPlaces(List.of(first), firstSeen, firstSeen, expires).block();

        BusinessPlace updated = new BusinessPlace(
            null,
            null,
            "N",
            9001L,
            "New Bakery",
            "\u0644\u0648\u0644\u0648",
            BrandNormalizer.normalize("New Bakery"),
            "lulu",
            "food_drink.grocery",
            "new.example.test",
            "Second address",
            "riyadh",
            RIYADH_LAT + 0.001,
            RIYADH_LON + 0.001,
            "OSM",
            null
        );
        repository.upsertOsmPlaces(List.of(updated), secondSeen, secondSeen, expires.plus(1, ChronoUnit.HOURS)).block();

        Long count = db
            .sql("SELECT count(*) FROM business_place WHERE source = 'OSM' AND osm_type = 'N' AND osm_id = 9001")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(count).isEqualTo(1L);

        LocalDateTime firstSeenAt = db
            .sql("SELECT first_seen_at FROM business_place WHERE osm_id = 9001")
            .map((row, md) -> row.get(0, LocalDateTime.class))
            .one()
            .block();
        LocalDateTime lastSeenAt = db
            .sql("SELECT last_seen_at FROM business_place WHERE osm_id = 9001")
            .map((row, md) -> row.get(0, LocalDateTime.class))
            .one()
            .block();
        String nameEn = db
            .sql("SELECT name_en FROM business_place WHERE osm_id = 9001")
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
        assertThat(firstSeenAt).isEqualTo(utc(firstSeen));
        assertThat(lastSeenAt).isEqualTo(utc(secondSeen));
        assertThat(nameEn).isEqualTo("New Bakery");
    }

    @Test
    void find_osm_places_in_box_returns_unexpired_osm_rows_inside_the_box_only() {
        seedBrand("lulu", "LuLu", "food_drink.grocery");
        Instant now = Instant.parse("2026-12-29T10:00:00Z");
        Instant seen = Instant.parse("2026-12-29T09:00:00Z");
        Instant later = Instant.parse("2026-12-29T15:00:00Z");
        Instant earlier = Instant.parse("2026-12-29T09:30:00Z");

        BusinessPlace inside = osmPlace("N", 9101L, "Inside Cafe", RIYADH_LAT, RIYADH_LON);
        BusinessPlace outside = osmPlace("N", 9102L, "Far Cafe", RIYADH_LAT + 1.0, RIYADH_LON);
        BusinessPlace expired = osmPlace("N", 9103L, "Expired Cafe", RIYADH_LAT, RIYADH_LON);
        repository.upsertOsmPlaces(List.of(inside), seen, seen, later).block();
        repository.upsertOsmPlaces(List.of(outside), seen, seen, later).block();
        repository.upsertOsmPlaces(List.of(expired), seen, seen, earlier).block();

        GeoBox box = GeoBox.around(RIYADH_LAT, RIYADH_LON, 10_000);
        List<BusinessPlace> places = repository.findOsmPlacesInBox(box, now).collectList().block();

        assertThat(places).hasSize(1);
        BusinessPlace place = places.get(0);
        assertThat(place.id()).isNotNull();
        assertThat(place.branchId()).isNull();
        assertThat(place.osmType()).isEqualTo("N");
        assertThat(place.osmId()).isEqualTo(9101L);
        assertThat(place.nameEn()).isEqualTo("Inside Cafe");
        assertThat(place.normalizedName()).isEqualTo(BrandNormalizer.normalize("Inside Cafe"));
        assertThat(place.source()).isEqualTo("OSM");
        assertThat(place.distanceMetres()).isNull();
        assertThat(place.latitude()).isEqualTo(RIYADH_LAT);
        assertThat(place.longitude()).isEqualTo(RIYADH_LON);
    }

    @Test
    void upserts_and_finds_grid_cells_per_provider() {
        Instant now = Instant.parse("2026-12-29T10:00:00Z");
        List<NearbyGrid.GridCell> cells = List.of(new NearbyGrid.GridCell(933, 494), new NearbyGrid.GridCell(934, 494));

        repository.upsertCells("OSM", cells, "FRESH", now, now.plus(24, ChronoUnit.HOURS), 3, null).block();

        List<NearbyGridCell> found = repository.findCells("OSM", cells).collectList().block();
        assertThat(found).hasSize(2);
        assertThat(found).allSatisfy(cell -> {
            assertThat(cell.provider()).isEqualTo("OSM");
            assertThat(cell.status()).isEqualTo("FRESH");
            assertThat(cell.fetchedAt()).isEqualTo(now);
            assertThat(cell.expiresAt()).isEqualTo(now.plus(24, ChronoUnit.HOURS));
            assertThat(cell.resultCount()).isEqualTo(3);
            assertThat(cell.lastErrorCode()).isNull();
        });

        repository.upsertCells("OSM", List.of(new NearbyGrid.GridCell(933, 494)), "ERROR", now, now, 0, "http_504").block();

        NearbyGridCell updated = repository.findCells("OSM", List.of(new NearbyGrid.GridCell(933, 494))).collectList().block().get(0);
        assertThat(updated.status()).isEqualTo("ERROR");
        assertThat(updated.lastErrorCode()).isEqualTo("http_504");
        assertThat(repository.findCells("OTHER", cells).collectList().block()).isEmpty();
    }

    @Test
    void deletes_expired_osm_places_and_expired_grid_cells() {
        seedBrand("lulu", "LuLu", "food_drink.grocery");
        Instant now = Instant.parse("2026-12-29T10:00:00Z");
        Instant seen = now.minus(8, ChronoUnit.DAYS);

        BusinessPlace expiredPlace = osmPlace("N", 9201L, "Expired Cafe", RIYADH_LAT, RIYADH_LON);
        BusinessPlace livePlace = osmPlace("N", 9202L, "Live Cafe", RIYADH_LAT, RIYADH_LON);
        repository.upsertOsmPlaces(List.of(expiredPlace), seen, seen, now.minus(1, ChronoUnit.HOURS)).block();
        repository.upsertOsmPlaces(List.of(livePlace), seen, seen, now.plus(1, ChronoUnit.HOURS)).block();
        repository.upsertCells("OSM", List.of(new NearbyGrid.GridCell(933, 494)), "FRESH", seen, now.minus(1, ChronoUnit.HOURS), 1, null).block();
        repository.upsertCells("OSM", List.of(new NearbyGrid.GridCell(934, 494)), "FRESH", now, now.plus(1, ChronoUnit.HOURS), 1, null).block();

        Long deleted = repository.deleteExpiredPlaces(now).block();

        assertThat(deleted).isEqualTo(2L);
        Long placesLeft = db
            .sql("SELECT count(*) FROM business_place WHERE source = 'OSM'")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        Long gridsLeft = db
            .sql("SELECT count(*) FROM nearby_grid_cell")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(placesLeft).isEqualTo(1L);
        assertThat(gridsLeft).isEqualTo(1L);
    }
}
