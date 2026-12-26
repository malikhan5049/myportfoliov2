package com.okta.developer.mfg.service.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;

@IntegrationTest
class SaleSeasonImportServiceIT {

    private static final List<String> COLUMNS = List.of(
        "season_key",
        "name_en",
        "name_ar",
        "start_date",
        "end_date",
        "region",
        "confidence",
        "source_url",
        "last_verified_at",
        "notes"
    );

    private static final String HEADER = String.join(",", COLUMNS) + "\n";

    @Autowired
    SaleSeasonImportService seasons;

    @Autowired
    DatabaseClient db;

    @Autowired
    TestDataCleaner cleaner;

    @TempDir
    Path dir;

    @BeforeEach
    void clean() {
        cleaner.purgeAll().block();
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void imports_curated_seasons_and_reimport_upserts_by_key() {
        SaleSeasonImportReport first = seasons.importSeasons(SeedPaths.DIR.resolve("sale-seasons.csv")).block();

        assertThat(first).isNotNull();
        assertThat(first.rowsRead()).isEqualTo(7);
        assertThat(first.created()).isEqualTo(7);
        assertThat(first.updated()).isZero();
        assertThat(first.rejected()).isZero();
        assertThat(first.rejections()).isEmpty();
        assertThat(first.warnings()).isEmpty();
        assertThat(seasonCount()).isEqualTo(7);

        assertThat(stringByKey("name_en", "white-friday-2027")).isEqualTo("White Friday");
        assertThat(stringByKey("name_ar", "white-friday-2027")).isNotBlank();
        assertThat(stringByKey("to_char(start_date, 'YYYY-MM-DD')", "white-friday-2027")).isEqualTo("2027-11-26");
        assertThat(stringByKey("to_char(end_date, 'YYYY-MM-DD')", "white-friday-2027")).isEqualTo("2027-11-29");
        assertThat(stringByKey("region", "white-friday-2027")).isEqualTo("KSA");
        assertThat(stringByKey("confidence", "white-friday-2027")).isEqualTo("MEDIUM");
        assertThat(stringByKey("source_url", "white-friday-2027")).isEqualTo(
            "https://salla.com/en/tools/seasons-calendar/seasons/white-friday-2027"
        );
        assertThat(stringByKey("to_char(last_verified_at, 'YYYY-MM-DD HH24:MI:SS')", "white-friday-2027")).isEqualTo("2026-12-25 00:00:00");
        assertThat(stringByKey("notes", "white-friday-2027")).isNotBlank();

        SaleSeasonImportReport second = seasons.importSeasons(SeedPaths.DIR.resolve("sale-seasons.csv")).block();

        assertThat(second).isNotNull();
        assertThat(second.rowsRead()).isEqualTo(7);
        assertThat(second.created()).isZero();
        assertThat(second.updated()).isEqualTo(7);
        assertThat(second.rejected()).isZero();
        assertThat(second.warnings()).isEmpty();
        assertThat(seasonCount()).isEqualTo(7);
    }

    @Test
    void warns_when_name_ar_is_missing_but_still_imports_the_row() throws Exception {
        String csv =
            HEADER +
            String.join(
                ",",
                "with-arabic",
                "With Arabic",
                "Arabic name",
                "2027-06-01",
                "2027-06-05",
                "KSA",
                "HIGH",
                "https://example.test/with-arabic",
                "2026-12-25",
                "note"
            ) +
            "\n" +
            row(
                "without-arabic",
                "Without Arabic",
                "2027-07-01",
                "2027-07-05",
                "KSA",
                "HIGH",
                "https://example.test/without-arabic",
                "2026-12-25"
            );
        Path file = dir.resolve("missing-arabic.csv");
        Files.writeString(file, csv, StandardCharsets.UTF_8);

        SaleSeasonImportReport report = seasons.importSeasons(file).block();

        assertThat(report).isNotNull();
        assertThat(report.rowsRead()).isEqualTo(2);
        assertThat(report.created()).isEqualTo(2);
        assertThat(report.rejected()).isZero();
        assertThat(report.warnings()).containsOnlyKeys(WarningCode.MISSING_ARABIC);
        assertThat(report.warnings()).containsEntry(WarningCode.MISSING_ARABIC, 1);
        assertThat(countByKey("with-arabic")).isEqualTo(1);
        assertThat(countByKey("without-arabic")).isEqualTo(1);
    }

    @Test
    void rejects_rows_with_missing_source_url_invalid_confidence_or_bad_dates() throws Exception {
        String csv =
            HEADER +
            row("ok-season", "Valid Season", "2027-01-01", "2027-01-05", "KSA", "HIGH", "https://example.test/season", "2026-12-25") +
            row("missing-source", "Missing Source", "2027-02-01", "2027-02-02", "KSA", "HIGH", "", "2026-12-25") +
            row("bad-confidence", "Bad Confidence", "2027-03-01", "2027-03-02", "KSA", "CERTAIN", "https://example.test/a", "2026-12-25") +
            row("bad-end-date", "Bad End", "2027-04-05", "2027-13-01", "KSA", "HIGH", "https://example.test/b", "2026-12-25") +
            row("", "Missing Key", "2027-05-01", "2027-05-02", "", "HIGH", "https://example.test/c", "not-a-date");
        Path file = dir.resolve("mixed-sale-seasons.csv");
        Files.writeString(file, csv, StandardCharsets.UTF_8);

        SaleSeasonImportReport report = seasons.importSeasons(file).block();

        assertThat(report).isNotNull();
        assertThat(report.rowsRead()).isEqualTo(5);
        assertThat(report.created()).isEqualTo(1);
        assertThat(report.updated()).isZero();
        assertThat(report.rejected()).isEqualTo(4);
        assertThat(report.rejections())
            .extracting(SaleSeasonRowRejection::seasonKey)
            .containsExactly("missing-source", "bad-confidence", "bad-end-date", null);
        assertThat(allReasons(report)).anyMatch(reason -> reason.contains("source_url"));
        assertThat(allReasons(report)).anyMatch(reason -> reason.contains("confidence"));
        assertThat(allReasons(report)).anyMatch(reason -> reason.contains("end_date"));
        assertThat(report.rejections().get(3).reasons())
            .anyMatch(reason -> reason.contains("season_key"))
            .anyMatch(reason -> reason.contains("region"))
            .anyMatch(reason -> reason.contains("last_verified_at"));

        assertThat(countByKey("ok-season")).isEqualTo(1);
        assertThat(countByKey("missing-source")).isZero();
        assertThat(countByKey("bad-confidence")).isZero();
        assertThat(countByKey("bad-end-date")).isZero();
        assertThat(seasonCount()).isEqualTo(1);
    }

    @Test
    void a_file_missing_a_required_header_column_is_a_format_exception() throws Exception {
        Path file = dir.resolve("bad-header.csv");
        Files.writeString(file, "season_key,name_en\nx,Some Season\n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> seasons.importSeasons(file).block())
            .isInstanceOf(SaleSeasonCsvFormatException.class)
            .hasMessageContaining("start_date");
    }

    private static String row(
        String key,
        String nameEn,
        String startDate,
        String endDate,
        String region,
        String confidence,
        String sourceUrl,
        String lastVerifiedAt
    ) {
        return String.join(",", key, nameEn, "", startDate, endDate, region, confidence, sourceUrl, lastVerifiedAt, "note") + "\n";
    }

    private static List<String> allReasons(SaleSeasonImportReport report) {
        return report
            .rejections()
            .stream()
            .flatMap(rejection -> rejection.reasons().stream())
            .toList();
    }

    private long seasonCount() {
        Long count = db
            .sql("SELECT count(*) FROM sale_season")
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(count).isNotNull();
        return count;
    }

    private long countByKey(String key) {
        Long count = db
            .sql("SELECT count(*) FROM sale_season WHERE key = :key")
            .bind("key", key)
            .map((row, metadata) -> row.get(0, Long.class))
            .one()
            .block();
        assertThat(count).isNotNull();
        return count;
    }

    private String stringByKey(String columnExpression, String key) {
        return db
            .sql("SELECT " + columnExpression + " FROM sale_season WHERE key = :key")
            .bind("key", key)
            .map((row, metadata) -> row.get(0, String.class))
            .one()
            .block();
    }
}
