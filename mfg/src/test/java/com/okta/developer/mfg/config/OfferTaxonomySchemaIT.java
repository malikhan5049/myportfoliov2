package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyClassifier;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferTaxonomySchemaIT {

    @Autowired
    DatabaseClient db;

    @Test
    void seeds_fifty_five_domains_and_thirteen_offer_types_with_bilingual_labels() {
        Map<String, Long> counts = db
            .sql("SELECT dimension, count(*) AS term_count FROM taxonomy_term GROUP BY dimension")
            .map((row, md) -> Map.entry(row.get("dimension", String.class), row.get("term_count", Long.class)))
            .all()
            .collectMap(Map.Entry::getKey, Map.Entry::getValue)
            .block();
        assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of("DOMAIN", 55L, "OFFER_TYPE", 13L));

        assertThat(termValue("food_drink.grocery", "label_en")).isEqualTo("Groceries");
        assertThat(termValue("food_drink.grocery", "label_ar")).isEqualTo("البقالة");
        assertThat(termValue("food_drink.grocery", "parent_code")).isEqualTo("food_drink");
        assertThat(termValue("food_drink.grocery", "dimension")).isEqualTo("DOMAIN");
        assertThat(termValue("food_drink", "label_en")).isEqualTo("Food & drink");
        assertThat(termValue("food_drink", "label_ar")).isNotBlank();
        assertThat(termValue("food_drink", "parent_code")).isEmpty();
        assertThat(termValue("coupon_code", "label_ar")).isNotBlank();
        assertThat(termValue("coupon_code", "dimension")).isEqualTo("OFFER_TYPE");
        assertThat(termValue("card_offer", "dimension")).isEqualTo("OFFER_TYPE");
        assertThat(termValue("card_offer", "label_ar")).isNotBlank();
        assertThat(termValue("other_offer", "dimension")).isEqualTo("OFFER_TYPE");
        assertThat(termValue("other_offer", "label_en")).isEqualTo("Other");
        assertThat(termValue("other_offer", "label_ar")).isEqualTo("أخرى");
        assertThat(termValue("other.general", "dimension")).isEqualTo("DOMAIN");

        Long inactive = scalar("SELECT count(*) FROM taxonomy_term WHERE active = false");
        assertThat(inactive).isZero();
        Long missingLabels = scalar(
            "SELECT count(*) FROM taxonomy_term WHERE label_en IS NULL OR trim(label_en) = '' OR label_ar IS NULL OR trim(label_ar) = ''"
        );
        assertThat(missingLabels).isZero();
    }

    @Test
    void every_classifier_emitted_code_exists_in_seeded_taxonomy() {
        Set<String> seedCodes = db
            .sql("SELECT code FROM taxonomy_term")
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .map(Set::copyOf)
            .block();
        Set<String> emittedCodes = OfferTaxonomyClassifier.emittedCodes();
        assertThat(emittedCodes).contains("other.general", "other_offer", "food_drink.grocery", "coupon_code");
        assertThat(seedCodes).hasSize(68).containsAll(emittedCodes);
    }

    @Test
    void offer_taxonomy_term_has_composite_pk_and_indexes() {
        assertThat(indexDef("ix_offer_taxonomy_term__term")).isEqualTo(
            "CREATE INDEX ix_offer_taxonomy_term__term ON public.offer_taxonomy_term USING btree (term_code, offer_id)"
        );
        assertThat(indexDef("ix_offer_taxonomy_term__offer")).isEqualTo(
            "CREATE INDEX ix_offer_taxonomy_term__offer ON public.offer_taxonomy_term USING btree (offer_id)"
        );

        List<String> pkColumns = db
            .sql(
                "SELECT a.attname FROM pg_index i " +
                    "JOIN pg_class c ON c.oid = i.indexrelid " +
                    "JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY(i.indkey) " +
                    "WHERE c.relname = 'pk_offer_taxonomy_term' AND i.indisprimary"
            )
            .map((row, md) -> row.get(0, String.class))
            .all()
            .collectList()
            .block();
        assertThat(pkColumns).containsExactlyInAnyOrder("offer_id", "term_code");

        Long foreignKeys = scalar(
            "SELECT count(*) FROM information_schema.table_constraints " +
                "WHERE constraint_schema = 'public' AND constraint_type = 'FOREIGN KEY' AND table_name = 'offer_taxonomy_term'"
        );
        assertThat(foreignKeys).isEqualTo(2L);

        ColumnRow taxonomyVersion = column("offer", "taxonomy_version");
        assertThat(taxonomyVersion).isNotNull();
        assertThat(taxonomyVersion.dataType()).isEqualTo("integer");
        assertThat(taxonomyVersion.nullable()).isEqualTo("YES");

        ColumnRow confidence = column("offer_taxonomy_term", "confidence");
        assertThat(confidence).isNotNull();
        assertThat(confidence.dataType()).isEqualTo("numeric");

        ColumnRow active = column("taxonomy_term", "active");
        assertThat(active).isNotNull();
        assertThat(active.dataType()).isEqualTo("boolean");
        assertThat(active.nullable()).isEqualTo("NO");
        assertThat(active.defaultValue()).contains("true");

        ColumnRow primary = column("offer_taxonomy_term", "is_primary");
        assertThat(primary).isNotNull();
        assertThat(primary.nullable()).isEqualTo("NO");
        assertThat(primary.defaultValue()).contains("false");
    }

    @Test
    void every_parent_code_references_an_existing_root() {
        Long domainRoots = scalar("SELECT count(*) FROM taxonomy_term WHERE dimension = 'DOMAIN' AND parent_code IS NULL");
        Long domainChildren = scalar("SELECT count(*) FROM taxonomy_term WHERE dimension = 'DOMAIN' AND parent_code IS NOT NULL");
        Long offerTypeRoots = scalar("SELECT count(*) FROM taxonomy_term WHERE dimension = 'OFFER_TYPE' AND parent_code IS NULL");
        assertThat(domainRoots).isEqualTo(11L);
        assertThat(domainChildren).isEqualTo(44L);
        assertThat(offerTypeRoots).isEqualTo(13L);

        Long orphanParents = scalar(
            "SELECT count(*) FROM taxonomy_term t " +
                "LEFT JOIN taxonomy_term p ON p.code = t.parent_code " +
                "WHERE t.parent_code IS NOT NULL AND (p.code IS NULL OR p.dimension <> 'DOMAIN' OR p.parent_code IS NOT NULL)"
        );
        assertThat(orphanParents).isZero();

        assertThat(termValue("shopping.fashion", "parent_code")).isEqualTo("shopping");
        assertThat(termValue("other.general", "parent_code")).isEqualTo("other");
        assertThat(termValue("coupon_code", "parent_code")).isEmpty();
    }

    private Long scalar(String sql) {
        return db.sql(sql).map((row, md) -> row.get(0, Long.class)).one().block();
    }

    private String termValue(String code, String column) {
        return db
            .sql("SELECT COALESCE(CAST(" + column + " AS varchar), '') FROM taxonomy_term WHERE code = :code")
            .bind("code", code)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
    }

    private String indexDef(String indexName) {
        return db
            .sql("SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND indexname = :n")
            .bind("n", indexName)
            .map((row, md) -> row.get(0, String.class))
            .one()
            .block();
    }

    private ColumnRow column(String table, String columnName) {
        return db
            .sql(
                "SELECT data_type, is_nullable, column_default FROM information_schema.columns " +
                    "WHERE table_schema = 'public' AND table_name = :t AND column_name = :c"
            )
            .bind("t", table)
            .bind("c", columnName)
            .map((row, md) -> new ColumnRow(row.get("data_type", String.class), row.get("is_nullable", String.class), row.get("column_default", String.class)))
            .one()
            .block();
    }

    private record ColumnRow(String dataType, String nullable, String defaultValue) {}
}