package com.okta.developer.mfg;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferLifecycleSchemaIT {

    @Autowired
    DatabaseClient db;

    @Test
    void offer_lifecycle_columns_and_status_history_exist() {
        List<String> columns = offerLifecycleColumns();
        assertThat(columns).containsExactlyInAnyOrder("expired_at", "withdrawn_at", "last_seen_at");

        List<String> types = offerLifecycleColumnTypes();
        assertThat(types).containsOnly("timestamp without time zone");

        Integer historyTables = tableCount("offer_status_history");
        assertThat(historyTables).isEqualTo(1);

        List<String> notNull = notNullColumns("offer_status_history");
        assertThat(notNull).contains("to_status", "reason", "occurred_at");

        Integer fk = foreignKeyCount("offer_status_history", "fk_offer_status_history__offer_id");
        assertThat(fk).isEqualTo(1);
    }

    @Test
    void import_run_tables_exist() {
        assertThat(tableCount("import_run")).isEqualTo(1);
        assertThat(tableCount("import_rejected_row")).isEqualTo(1);
        assertThat(foreignKeyCount("import_rejected_row", "fk_import_rejected_row__import_run_id")).isEqualTo(1);
    }

    @Test
    void offer_insights_snapshot_table_exists_with_its_columns_and_primary_key() {
        assertThat(tableCount("offer_insights_snapshot")).isEqualTo(1);

        List<String> columns = db.sql(
            "SELECT column_name FROM information_schema.columns " +
            "WHERE table_schema = 'public' AND table_name = 'offer_insights_snapshot'"
        )
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        assertThat(columns).containsExactlyInAnyOrder("scope_key", "payload", "generated_at");

        List<String> notNull = notNullColumns("offer_insights_snapshot");
        assertThat(notNull).containsExactlyInAnyOrder("scope_key", "payload", "generated_at");

        Integer primaryKey = db.sql(
            "SELECT count(*) FROM information_schema.table_constraints " +
            "WHERE table_schema = 'public' AND table_name = 'offer_insights_snapshot' AND constraint_type = 'PRIMARY KEY'"
        )
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .map(Long::intValue)
            .block();
        assertThat(primaryKey).isEqualTo(1);
    }

    private List<String> offerLifecycleColumns() {
        return db.sql(
            "SELECT column_name FROM information_schema.columns " +
            "WHERE table_schema = 'public' AND table_name = 'offer' " +
            "AND column_name IN ('expired_at', 'withdrawn_at', 'last_seen_at')"
        )
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
    }

    private List<String> offerLifecycleColumnTypes() {
        return db.sql(
            "SELECT data_type FROM information_schema.columns " +
            "WHERE table_schema = 'public' AND table_name = 'offer' " +
            "AND column_name IN ('expired_at', 'withdrawn_at', 'last_seen_at')"
        )
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
    }

    private Integer tableCount(String tableName) {
        return db.sql(
            "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name = :t"
        )
            .bind("t", tableName)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .map(Long::intValue)
            .block();
    }

    private List<String> notNullColumns(String tableName) {
        return db.sql(
            "SELECT column_name FROM information_schema.columns " +
            "WHERE table_schema = 'public' AND table_name = :t AND is_nullable = 'NO'"
        )
            .bind("t", tableName)
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
    }

    private Integer foreignKeyCount(String tableName, String constraintName) {
        return db.sql(
            "SELECT count(*) FROM information_schema.table_constraints " +
            "WHERE table_schema = 'public' AND table_name = :t AND constraint_name = :c " +
            "AND constraint_type = 'FOREIGN KEY'"
        )
            .bind("t", tableName)
            .bind("c", constraintName)
            .map((row, md) -> row.get(0, Long.class))
            .one()
            .map(Long::intValue)
            .block();
    }
}
