package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@IntegrationTest
class SchemaIndexIT {

    @Autowired
    DatabaseClient db;

    @Test
    void branch_gist_index_is_the_expression_the_query_writes() {
        String def = indexDef("idx_branch__location_gist").block();
        assertThat(def).isEqualTo(
            "CREATE INDEX idx_branch__location_gist ON public.branch USING gist " + "(st_setsrid(st_makepoint(longitude, latitude), 4326))"
        );
    }

    @Test
    void offer_source_key_is_unique() {
        List<String> cols = uniqueIndexColumns("ux_offer__source_id_offer_key").collectList().block();
        assertThat(cols).containsExactlyInAnyOrder("source_id", "offer_key");
    }

    @Test
    void observation_dedupe_merchant_and_source_freshness_indexes_exist() {
        assertThat(indexDef("ix_offer__serving").block()).isEqualTo(
            "CREATE INDEX ix_offer__serving ON public.offer USING btree (status, last_observed_at, market_scope, country_code)"
        );
        assertThat(indexDef("ix_offer__dedupe_v2").block()).isEqualTo(
            "CREATE INDEX ix_offer__dedupe_v2 ON public.offer USING btree (dedupe_key_v2)"
        );
        assertThat(indexDef("ix_offer__merchant").block()).isEqualTo(
            "CREATE INDEX ix_offer__merchant ON public.offer USING btree (merchant_id)"
        );
        assertThat(indexDef("ix_offer__source_freshness").block()).isEqualTo(
            "CREATE INDEX ix_offer__source_freshness ON public.offer USING btree (source_id, last_observed_at DESC)"
        );
    }

    @Test
    void planner_uses_the_gist_index_for_the_prefilter() {
        String plan = plan();
        assertThat(plan).contains("idx_branch__location_gist");
    }

    private Mono<String> indexDef(String indexName) {
        return db.sql("SELECT indexdef FROM pg_indexes WHERE indexname = :n")
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class))
            .one();
    }

    private Flux<String> uniqueIndexColumns(String indexName) {
        return db.sql(
            "SELECT a.attname FROM pg_index i " +
            "JOIN pg_class c ON c.oid = i.indexrelid " +
            "JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY(i.indkey) " +
            "WHERE c.relname = :n AND i.indisunique"
        )
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class))
            .all();
    }

    private String plan() {
        String explain =
            "EXPLAIN (COSTS OFF) SELECT b.id FROM branch b " +
            "WHERE ST_SetSRID(ST_MakePoint(b.longitude, b.latitude), 4326) " +
            "&& ST_MakeEnvelope(46.5, 24.6, 46.8, 24.8, 4326)";
        return db.inConnectionMany(connection ->
            Mono.from(connection.createStatement("SET enable_seqscan = off").execute())
                .thenMany(Flux.from(connection.createStatement(explain).execute()))
                .flatMap(result -> Flux.from(result.map((row, md) -> row.get(0, String.class))))
                .concatWith(Mono.from(connection.createStatement("RESET enable_seqscan").execute()).thenMany(Flux.empty()))
        )
            .collectList()
            .map(lines -> String.join("\n", lines))
            .block();
    }
}
