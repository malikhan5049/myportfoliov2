package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferSchemaColumnsIT {

    private static final List<String> NEW_COLUMNS = List.of(
        "source_id",
        "source_name",
        "source_license",
        "source_attribution_url",
        "source_priority",
        "country_code",
        "market_scope",
        "city_key",
        "promo_code",
        "benefit_type",
        "benefit_value",
        "dedupe_key",
        "last_observed_at",
        "dedupe_key_v2",
        "taxonomy_version",
        "match_derived_version",
        "affiliate_merchant",
        "affiliate_program",
        "affiliate_destination_url",
        "affiliate_coupon_code",
        "affiliate_commission_type",
        "affiliate_commission_rate",
        "affiliate_cookie_window_days",
        "affiliate_disclosure",
        "affiliate_last_verified_at"
    );

    @Autowired
    DatabaseClient db;

    @Test
    void offer_source_market_columns_exist_with_expected_types_and_nulls() {
        Map<String, ColumnInfo> columns = new LinkedHashMap<>();
        db.sql(
            "SELECT column_name, data_type, character_maximum_length, numeric_precision, numeric_scale, " +
                "is_nullable, column_default " +
                "FROM information_schema.columns " +
                "WHERE table_schema = 'public' AND table_name = 'offer'"
        )
            .map((row, md) -> {
                String name = row.get("column_name", String.class);
                if (name != null && NEW_COLUMNS.contains(name)) {
                    columns.put(
                        name,
                        new ColumnInfo(
                            name,
                            row.get("data_type", String.class),
                            row.get("character_maximum_length", Integer.class),
                            row.get("numeric_precision", Integer.class),
                            row.get("numeric_scale", Integer.class),
                            row.get("is_nullable", String.class),
                            row.get("column_default", String.class)
                        )
                    );
                }
                return name;
            })
            .all()
            .collectList()
            .block();

        assertThat(columns.keySet()).containsExactlyInAnyOrderElementsOf(NEW_COLUMNS);

        assertColumn(columns, "source_id", "character varying", 64, null, null, "NO", null);
        assertColumn(columns, "source_name", "character varying", 255, null, null, "YES", null);
        assertColumn(columns, "source_license", "character varying", 64, null, null, "YES", null);
        assertColumn(columns, "source_attribution_url", "character varying", 1024, null, null, "YES", null);
        assertColumn(columns, "source_priority", "integer", null, 32, 0, "NO", "100");
        assertColumn(columns, "country_code", "character", 2, null, null, "YES", null);
        assertColumn(columns, "market_scope", "character varying", 16, null, null, "NO", "'GLOBAL'");
        assertColumn(columns, "city_key", "character varying", 64, null, null, "YES", null);
        assertColumn(columns, "promo_code", "character varying", 128, null, null, "YES", null);
        assertColumn(columns, "benefit_type", "character varying", 32, null, null, "YES", null);
        assertColumn(columns, "benefit_value", "numeric", null, 12, 2, "YES", null);
        assertColumn(columns, "dedupe_key", "character", 64, null, null, "YES", null);
        assertColumn(columns, "last_observed_at", "timestamp without time zone", null, null, null, "YES", null);
        assertColumn(columns, "dedupe_key_v2", "character varying", 64, null, null, "YES", null);
        assertColumn(columns, "taxonomy_version", "integer", null, 32, 0, "YES", null);
        assertColumn(columns, "match_derived_version", "integer", null, 32, 0, "YES", null);
        assertColumn(columns, "affiliate_merchant", "character varying", 128, null, null, "YES", null);
        assertColumn(columns, "affiliate_program", "character varying", 64, null, null, "YES", null);
        assertColumn(columns, "affiliate_destination_url", "character varying", 2048, null, null, "YES", null);
        assertColumn(columns, "affiliate_coupon_code", "character varying", 128, null, null, "YES", null);
        assertColumn(columns, "affiliate_commission_type", "character varying", 32, null, null, "YES", null);
        assertColumn(columns, "affiliate_commission_rate", "numeric", null, 9, 4, "YES", null);
        assertColumn(columns, "affiliate_cookie_window_days", "integer", null, 32, 0, "YES", null);
        assertColumn(columns, "affiliate_disclosure", "boolean", null, null, null, "NO", "false");
        assertColumn(columns, "affiliate_last_verified_at", "timestamp without time zone", null, null, null, "YES", null);
    }

    @Test
    void offer_source_key_unique_index_replaces_source_tier_index() {
        Integer oldIndex = db.sql("SELECT count(*) FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'ux_offer__source_tier_offer_key'")
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .map(Long::intValue)
            .block();
        assertThat(oldIndex).isZero();

        List<String> columns = db.sql(
            "SELECT a.attname FROM pg_index i " +
                "JOIN pg_class c ON c.oid = i.indexrelid " +
                "JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY(i.indkey) " +
                "WHERE c.relname = :n AND i.indisunique"
        )
            .bind("n", "ux_offer__source_id_offer_key")
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        assertThat(columns).containsExactlyInAnyOrder("source_id", "offer_key");
    }

    @Test
    void market_city_and_dedupe_indexes_exist_with_expected_columns() {
        assertThat(indexDef("idx_offer__market_channel_status")).isEqualTo(
            "CREATE INDEX idx_offer__market_channel_status ON public.offer USING btree (market_scope, country_code, status, channel)"
        );
        assertThat(indexDef("idx_offer__city_key_status")).isEqualTo(
            "CREATE INDEX idx_offer__city_key_status ON public.offer USING btree (city_key, status)"
        );
        assertThat(indexDef("idx_offer__dedupe_key")).isEqualTo(
            "CREATE INDEX idx_offer__dedupe_key ON public.offer USING btree (dedupe_key)"
        );
    }

    private String indexDef(String indexName) {
        return db.sql("SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND indexname = :n")
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
    }

    private static void assertColumn(
        Map<String, ColumnInfo> columns,
        String name,
        String dataType,
        Integer charLength,
        Integer numericPrecision,
        Integer numericScale,
        String nullable,
        String defaultValueFragment
    ) {
        ColumnInfo info = columns.get(name);
        assertThat(info).as("column %s", name).isNotNull();
        assertThat(info.dataType()).as("%s data_type", name).isEqualTo(dataType);
        assertThat(info.characterMaximumLength()).as("%s length", name).isEqualTo(charLength);
        assertThat(info.numericPrecision()).as("%s numeric precision", name).isEqualTo(numericPrecision);
        assertThat(info.numericScale()).as("%s numeric scale", name).isEqualTo(numericScale);
        assertThat(info.nullable()).as("%s nullability", name).isEqualTo(nullable);
        if (defaultValueFragment == null) {
            assertThat(info.defaultValue()).as("%s default", name).isNull();
        } else {
            assertThat(info.defaultValue()).as("%s default", name).contains(defaultValueFragment);
        }
    }

    private record ColumnInfo(
        String name,
        String dataType,
        Integer characterMaximumLength,
        Integer numericPrecision,
        Integer numericScale,
        String nullable,
        String defaultValue
    ) {}
}
