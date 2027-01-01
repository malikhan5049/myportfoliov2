package com.okta.developer.mfg.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class OfferInsightsSnapshotRepositoryIT {

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    OfferInsightsSnapshotRepository repository;

    @BeforeEach
    void purge_before() {
        cleaner.purgeAll().block();
        deleteSnapshots();
    }

    @AfterEach
    void purge_after() {
        deleteSnapshots();
        cleaner.purgeAll().block();
    }

    private void deleteSnapshots() {
        db.sql("DELETE FROM offer_insights_snapshot").fetch().rowsUpdated().block();
    }

    private Long freshOffer(String key, Long merchantId) {
        return Fixtures.insertOffer(
            db,
            key,
            DatasetTier.CORE,
            OfferStatus.ACTIVE,
            "Snapshot " + key,
            null,
            "Snapshot probe",
            null,
            OfferCategory.GROCERY,
            OfferChannel.IN_STORE,
            null,
            null,
            null,
            "SAR",
            "https://example.test/offers/" + key,
            LocalDateTime.now(ZoneOffset.UTC).minusMinutes(5),
            "HIGH",
            null,
            null,
            null,
            merchantId,
            null
        );
    }

    private void execute(String sql, Object... bindings) {
        DatabaseClient.GenericExecuteSpec spec = db.sql(sql);
        for (int i = 0; i < bindings.length; i += 2) {
            spec = spec.bind((String) bindings[i], bindings[i + 1]);
        }
        spec.fetch().rowsUpdated().block();
    }

    @Test
    void upsert_inserts_a_row_and_overwrites_the_same_scope_key_on_conflict() {
        Instant first = Instant.parse("2027-01-01T10:00:00Z");
        repository.upsert("ALL", "{\"totalOffers\":1}", first).block();

        OfferInsightsSnapshotRepository.SnapshotRow found = repository.findByScopeKey("ALL").block();
        assertThat(found).isNotNull();
        assertThat(found.scopeKey()).isEqualTo("ALL");
        assertThat(found.payload()).isEqualTo("{\"totalOffers\":1}");
        assertThat(found.generatedAt()).isEqualTo(first);

        Instant second = first.plusSeconds(90);
        repository.upsert("ALL", "{\"totalOffers\":2}", second).block();

        OfferInsightsSnapshotRepository.SnapshotRow updated = repository.findByScopeKey("ALL").block();
        assertThat(updated).isNotNull();
        assertThat(updated.payload()).isEqualTo("{\"totalOffers\":2}");
        assertThat(updated.generatedAt()).isEqualTo(second);

        Long rows = db
            .sql("SELECT count(*) FROM offer_insights_snapshot WHERE scope_key = 'ALL'")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(rows).as("upsert must update the existing row, not insert a duplicate").isEqualTo(1L);
    }

    @Test
    void upsert_keeps_distinct_scope_keys_apart() {
        Instant at = Instant.parse("2027-01-01T10:00:00Z");
        repository.upsert("ALL", "global", at).block();
        repository.upsert("COUNTRY:SA", "saudi", at.plusSeconds(1)).block();

        assertThat(repository.findByScopeKey("ALL").block().payload()).isEqualTo("global");
        assertThat(repository.findByScopeKey("COUNTRY:SA").block().payload()).isEqualTo("saudi");
        assertThat(repository.findByScopeKey("COUNTRY:AE").block()).isNull();
    }

    @Test
    void find_by_scope_key_returns_empty_when_missing() {
        assertThat(repository.findByScopeKey("ALL").block()).isNull();
    }

    @Test
    void find_active_country_codes_lists_distinct_normalized_countries_of_servable_active_offers() {
        Long merchant = Fixtures.insertMerchant(db, "snap-country-m", "Snap Country", null, "GROCERY", null, null, null, null);

        Long saOne = freshOffer("snap-country-sa-1", merchant);
        execute("UPDATE offer SET country_code = 'sa' WHERE id = :id", "id", saOne);
        Long saTwo = freshOffer("snap-country-sa-2", merchant);
        execute("UPDATE offer SET country_code = 'SA' WHERE id = :id", "id", saTwo);
        Long ae = freshOffer("snap-country-ae", merchant);
        execute("UPDATE offer SET country_code = 'AE' WHERE id = :id", "id", ae);

        Long noCountry = freshOffer("snap-country-null", merchant);
        Long withdrawn = freshOffer("snap-country-withdrawn", merchant);
        execute("UPDATE offer SET country_code = 'GB', status = 'WITHDRAWN' WHERE id = :id", "id", withdrawn);
        Long stale = freshOffer("snap-country-stale", merchant);
        LocalDateTime staleAt = LocalDateTime.now(ZoneOffset.UTC).minusDays(8);
        execute(
            "UPDATE offer SET country_code = 'EG', last_observed_at = :observedAt, last_verified_at = :verifiedAt WHERE id = :id",
            "observedAt",
            staleAt,
            "verifiedAt",
            staleAt,
            "id",
            stale
        );
        assertThat(noCountry).isNotNull();

        List<String> codes = repository.findActiveCountryCodes(7).block();

        assertThat(codes).containsExactly("AE", "SA");
    }
}
