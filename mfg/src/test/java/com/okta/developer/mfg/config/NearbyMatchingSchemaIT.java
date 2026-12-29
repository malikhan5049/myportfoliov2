package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.IntegrationTest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class NearbyMatchingSchemaIT {

    private static final List<String> MATCHING_TABLES = List.of(
        "brand_registry",
        "brand_alias",
        "offer_brand",
        "offer_match_term",
        "business_place",
        "nearby_grid_cell",
        "city_boundary"
    );

    @Autowired
    DatabaseClient db;

    @Test
    void creates_all_matching_tables_columns_and_indexes() {
        List<String> tables = db
            .sql("SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ANY(:names)")
            .bind("names", MATCHING_TABLES.toArray(String[]::new))
            .map((row, md) -> row.get("table_name", String.class))
            .all()
            .collectList()
            .block();
        assertThat(tables).containsExactlyInAnyOrderElementsOf(MATCHING_TABLES);

        assertColumns(
            "brand_registry",
            Map.ofEntries(
                Map.entry("brand_key", "character varying|64|NO"),
                Map.entry("canonical_name_en", "character varying|160|NO"),
                Map.entry("canonical_name_ar", "character varying|160|YES"),
                Map.entry("category_code", "character varying|64|YES"),
                Map.entry("active", "boolean|null|NO")
            )
        );
        assertThat(column("brand_registry", "active").defaultValue()).contains("true");

        assertColumns(
            "brand_alias",
            Map.of(
                "brand_key",
                "character varying|64|NO",
                "alias_norm",
                "character varying|160|NO",
                "locale",
                "character varying|8|NO",
                "match_type",
                "character varying|16|YES",
                "priority",
                "integer|null|YES"
            )
        );

        assertColumns(
            "offer_brand",
            Map.of(
                "offer_id",
                "bigint|null|NO",
                "brand_key",
                "character varying|64|NO",
                "evidence",
                "character varying|24|YES",
                "confidence",
                "numeric|null|YES"
            )
        );
        ColumnInfo confidence = column("offer_brand", "confidence");
        assertThat(confidence.numericPrecision()).isEqualTo(4);
        assertThat(confidence.numericScale()).isEqualTo(3);

        assertColumns(
            "offer_match_term",
            Map.of(
                "offer_id",
                "bigint|null|NO",
                "term_norm",
                "character varying|120|NO",
                "term_type",
                "character varying|16|NO",
                "weight",
                "integer|null|YES",
                "source_field",
                "character varying|32|YES"
            )
        );

        assertColumns(
            "business_place",
            Map.ofEntries(
                Map.entry("id", "bigint|null|NO"),
                Map.entry("branch_id", "bigint|null|YES"),
                Map.entry("osm_type", "character|1|YES"),
                Map.entry("osm_id", "bigint|null|YES"),
                Map.entry("name_en", "character varying|255|YES"),
                Map.entry("name_ar", "character varying|255|YES"),
                Map.entry("normalized_name", "character varying|255|YES"),
                Map.entry("brand_key", "character varying|64|YES"),
                Map.entry("category_code", "character varying|64|YES"),
                Map.entry("website_host", "character varying|255|YES"),
                Map.entry("address_text", "character varying|512|YES"),
                Map.entry("city_key", "character varying|64|YES"),
                Map.entry("latitude", "double precision|null|YES"),
                Map.entry("longitude", "double precision|null|YES"),
                Map.entry("geom", "USER-DEFINED|null|YES"),
                Map.entry("source", "character varying|16|YES"),
                Map.entry("first_seen_at", "timestamp without time zone|null|YES"),
                Map.entry("last_seen_at", "timestamp without time zone|null|YES"),
                Map.entry("expires_at", "timestamp without time zone|null|YES")
            )
        );
        assertThat(column("business_place", "id").defaultValue()).contains("nextval");
        assertThat(column("business_place", "geom").udtName()).isEqualTo("geography");

        assertColumns(
            "nearby_grid_cell",
            Map.of(
                "grid_x",
                "integer|null|NO",
                "grid_y",
                "integer|null|NO",
                "provider",
                "character varying|16|NO",
                "status",
                "character varying|16|YES",
                "fetched_at",
                "timestamp without time zone|null|YES",
                "expires_at",
                "timestamp without time zone|null|YES",
                "result_count",
                "integer|null|YES",
                "last_error_code",
                "character varying|64|YES"
            )
        );

        assertColumns(
            "city_boundary",
            Map.of(
                "city_key",
                "character varying|64|NO",
                "boundary",
                "USER-DEFINED|null|YES",
                "source",
                "character varying|32|YES",
                "fetched_at",
                "timestamp without time zone|null|YES"
            )
        );
        assertThat(column("city_boundary", "boundary").udtName()).isEqualTo("geography");

        ColumnInfo merchantBrandKey = column("merchant", "brand_key");
        assertThat(merchantBrandKey).as("merchant.brand_key").isNotNull();
        assertThat(merchantBrandKey.dataType()).isEqualTo("character varying");
        assertThat(merchantBrandKey.characterMaximumLength()).isEqualTo(64);
        assertThat(merchantBrandKey.nullable()).isEqualTo("YES");

        assertPrimaryKey("pk_brand_registry", "brand_key");
        assertPrimaryKey("pk_brand_alias", "brand_key", "alias_norm", "locale");
        assertPrimaryKey("pk_offer_brand", "offer_id", "brand_key");
        assertPrimaryKey("pk_offer_match_term", "offer_id", "term_norm", "term_type");
        assertPrimaryKey("pk_business_place", "id");
        assertPrimaryKey("pk_nearby_grid_cell", "grid_x", "grid_y", "provider");
        assertPrimaryKey("pk_city_boundary", "city_key");

        assertUniqueIndex("ux_business_place__branch", "branch_id");
        assertUniqueIndex("ux_business_place__source_osm", "source", "osm_type", "osm_id");

        assertThat(indexDef("ix_brand_alias__norm")).isEqualTo(
            "CREATE INDEX ix_brand_alias__norm ON public.brand_alias USING btree (alias_norm, locale)"
        );
        assertThat(indexDef("ix_offer_brand__brand")).isEqualTo(
            "CREATE INDEX ix_offer_brand__brand ON public.offer_brand USING btree (brand_key, offer_id)"
        );
        assertThat(indexDef("ix_offer_match_term__term")).isEqualTo(
            "CREATE INDEX ix_offer_match_term__term ON public.offer_match_term USING btree (term_norm, term_type)"
        );
        assertThat(indexDef("ix_business_place__brand")).isEqualTo(
            "CREATE INDEX ix_business_place__brand ON public.business_place USING btree (brand_key)"
        );
        assertThat(indexDef("ix_business_place__city")).isEqualTo(
            "CREATE INDEX ix_business_place__city ON public.business_place USING btree (city_key)"
        );
        assertThat(indexDef("ix_business_place__expiry")).isEqualTo(
            "CREATE INDEX ix_business_place__expiry ON public.business_place USING btree (expires_at)"
        );
        assertThat(indexDef("ix_nearby_grid_cell__expiry")).isEqualTo(
            "CREATE INDEX ix_nearby_grid_cell__expiry ON public.nearby_grid_cell USING btree (expires_at)"
        );
        assertThat(indexDef("ix_business_place__geom")).contains("USING gist (geom)");
        assertThat(indexDef("ix_city_boundary__boundary")).contains("USING gist (boundary)");

        assertForeignKeys("brand_alias", List.of("FOREIGN KEY (brand_key) REFERENCES brand_registry(brand_key)"));
        assertForeignKeys(
            "offer_brand",
            List.of("FOREIGN KEY (offer_id) REFERENCES offer(id)", "FOREIGN KEY (brand_key) REFERENCES brand_registry(brand_key)")
        );
        assertForeignKeys("offer_match_term", List.of("FOREIGN KEY (offer_id) REFERENCES offer(id)"));
        assertForeignKeys(
            "business_place",
            List.of("FOREIGN KEY (branch_id) REFERENCES branch(id)", "FOREIGN KEY (brand_key) REFERENCES brand_registry(brand_key)")
        );
        assertForeignKeys("merchant", List.of("FOREIGN KEY (brand_key) REFERENCES brand_registry(brand_key)"));

        assertGeography("business_place", "geom", "POINT", 4326);
        assertGeography("city_boundary", "boundary", "MULTIPOLYGON", 4326);
    }

    @Test
    void constraints_are_enforced_for_matching_tables() {
        String brandKey = "schema-it-brand";
        String aliasNorm = "schema-it-alias";
        try {
            db.sql("DELETE FROM brand_alias WHERE brand_key = :k").bind("k", brandKey).fetch().rowsUpdated().block();
            db.sql("DELETE FROM brand_registry WHERE brand_key = :k").bind("k", brandKey).fetch().rowsUpdated().block();

            db.sql(
                "INSERT INTO brand_registry (brand_key, canonical_name_en, canonical_name_ar, category_code, active) " +
                    "VALUES (:k, 'Schema IT Brand', 'Schema IT Brand AR', 'other.general', true)"
            )
                .bind("k", brandKey)
                .fetch()
                .rowsUpdated()
                .block();

            assertThatThrownBy(() ->
                db
                    .sql("INSERT INTO brand_registry (brand_key, canonical_name_en) VALUES (:k, 'Duplicate')")
                    .bind("k", brandKey)
                    .fetch()
                    .rowsUpdated()
                    .block()
            ).hasMessageContaining("pk_brand_registry");

            assertThatThrownBy(() ->
                db
                    .sql(
                        "INSERT INTO brand_alias (brand_key, alias_norm, locale, match_type, priority) VALUES ('missing-brand', :n, 'en', 'exact', 1)"
                    )
                    .bind("n", aliasNorm)
                    .fetch()
                    .rowsUpdated()
                    .block()
            ).hasMessageContaining("fk_brand_alias__brand_key");

            Long inserted = db
                .sql("INSERT INTO brand_alias (brand_key, alias_norm, locale, match_type, priority) VALUES (:k, :n, 'en', 'exact', 1)")
                .bind("k", brandKey)
                .bind("n", aliasNorm)
                .fetch()
                .rowsUpdated()
                .block();
            assertThat(inserted).isEqualTo(1L);

            assertThatThrownBy(() ->
                db
                    .sql("INSERT INTO brand_alias (brand_key, alias_norm, locale, match_type, priority) VALUES (:k, :n, 'en', 'exact', 2)")
                    .bind("k", brandKey)
                    .bind("n", aliasNorm)
                    .fetch()
                    .rowsUpdated()
                    .block()
            ).hasMessageContaining("pk_brand_alias");
        } finally {
            db.sql("DELETE FROM brand_alias WHERE brand_key = :k").bind("k", brandKey).fetch().rowsUpdated().block();
            db.sql("DELETE FROM brand_registry WHERE brand_key = :k").bind("k", brandKey).fetch().rowsUpdated().block();
        }
    }

    private void assertColumns(String table, Map<String, String> expected) {
        Map<String, ColumnInfo> actual = new LinkedHashMap<>();
        db.sql(
            "SELECT column_name, data_type, udt_name, character_maximum_length, numeric_precision, numeric_scale, " +
                "is_nullable, column_default FROM information_schema.columns " +
                "WHERE table_schema = 'public' AND table_name = :t"
        )
            .bind("t", table)
            .map((row, md) -> {
                String name = row.get("column_name", String.class);
                actual.put(
                    name,
                    new ColumnInfo(
                        row.get("data_type", String.class),
                        row.get("udt_name", String.class),
                        row.get("character_maximum_length", Integer.class),
                        row.get("numeric_precision", Integer.class),
                        row.get("numeric_scale", Integer.class),
                        row.get("is_nullable", String.class),
                        row.get("column_default", String.class)
                    )
                );
                return name;
            })
            .all()
            .collectList()
            .block();

        assertThat(actual.keySet()).as("%s columns", table).containsExactlyInAnyOrderElementsOf(expected.keySet());
        expected.forEach((name, descriptor) -> {
            String[] parts = descriptor.split("\\|");
            ColumnInfo info = actual.get(name);
            assertThat(info.dataType()).as("%s.%s data_type", table, name).isEqualTo(parts[0]);
            if ("null".equals(parts[1])) {
                assertThat(info.characterMaximumLength()).as("%s.%s length", table, name).isNull();
            } else if (info.characterMaximumLength() != null) {
                assertThat(info.characterMaximumLength()).as("%s.%s length", table, name).isEqualTo(Integer.parseInt(parts[1]));
            }
            assertThat(info.nullable()).as("%s.%s nullable", table, name).isEqualTo(parts[2]);
        });
    }

    private ColumnInfo column(String table, String columnName) {
        return db
            .sql(
                "SELECT data_type, udt_name, character_maximum_length, numeric_precision, numeric_scale, " +
                    "is_nullable, column_default FROM information_schema.columns " +
                    "WHERE table_schema = 'public' AND table_name = :t AND column_name = :c"
            )
            .bind("t", table)
            .bind("c", columnName)
            .map((row, md) ->
                new ColumnInfo(
                    row.get("data_type", String.class),
                    row.get("udt_name", String.class),
                    row.get("character_maximum_length", Integer.class),
                    row.get("numeric_precision", Integer.class),
                    row.get("numeric_scale", Integer.class),
                    row.get("is_nullable", String.class),
                    row.get("column_default", String.class)
                )
            )
            .one()
            .block();
    }

    private void assertPrimaryKey(String constraintName, String... expectedColumns) {
        List<String> columns = db
            .sql(
                "SELECT a.attname FROM pg_index i " +
                    "JOIN pg_class c ON c.oid = i.indexrelid " +
                    "JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY(i.indkey) " +
                    "WHERE c.relname = :n AND i.indisprimary"
            )
            .bind("n", constraintName)
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        assertThat(columns).as("primary key %s", constraintName).containsExactlyInAnyOrder(expectedColumns);
    }

    private void assertUniqueIndex(String indexName, String... expectedColumns) {
        List<String> columns = db
            .sql(
                "SELECT a.attname FROM pg_index i " +
                    "JOIN pg_class c ON c.oid = i.indexrelid " +
                    "JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY(i.indkey) " +
                    "WHERE c.relname = :n AND i.indisunique"
            )
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        assertThat(columns).as("unique index %s", indexName).containsExactlyInAnyOrder(expectedColumns);
    }

    private void assertForeignKeys(String table, List<String> expectedDefinitions) {
        List<String> definitions = db
            .sql(
                "SELECT pg_get_constraintdef(c.oid) AS def FROM pg_constraint c " +
                    "JOIN pg_class t ON t.oid = c.conrelid " +
                    "JOIN pg_namespace n ON n.oid = t.relnamespace " +
                    "WHERE n.nspname = 'public' AND t.relname = :t AND c.contype = 'f'"
            )
            .bind("t", table)
            .map((row, md) -> row.get("def", String.class))
            .all()
            .collectList()
            .block();
        assertThat(definitions).as("%s foreign keys", table).containsExactlyInAnyOrderElementsOf(expectedDefinitions);
    }

    private void assertGeography(String table, String column, String expectedType, int expectedSrid) {
        Map<String, Object> row = db
            .sql(
                "SELECT upper(type) AS geo_type, srid FROM geography_columns WHERE f_table_schema = 'public' AND f_table_name = :t AND f_geography_column = :c"
            )
            .bind("t", table)
            .bind("c", column)
            .map((r, md) -> Map.<String, Object>of("type", r.get("geo_type", String.class), "srid", r.get("srid", Integer.class)))
            .one()
            .block();
        assertThat(row).as("%s.%s geography", table, column).isNotNull();
        assertThat(row.get("type")).isEqualTo(expectedType);
        assertThat(row.get("srid")).isEqualTo(expectedSrid);
    }

    private String indexDef(String indexName) {
        return db
            .sql("SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND indexname = :n")
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
    }

    private record ColumnInfo(
        String dataType,
        String udtName,
        Integer characterMaximumLength,
        Integer numericPrecision,
        Integer numericScale,
        String nullable,
        String defaultValue
    ) {}
}
