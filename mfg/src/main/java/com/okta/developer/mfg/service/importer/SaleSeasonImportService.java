package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Upserts the sale seasons in a CSV file through the same importer boundary as offers.
 *
 * <p>The identity of a season is {@code sale_season.key} ({@code season_key} in the file), backed by the unique
 * index {@code ux_sale_season__key}: a second run over the same file updates every row and creates none, and a
 * season missing from the file is left alone - nothing here deletes. {@code confidence} and {@code source_url} and
 * {@code last_verified_at} are re-asserted per row rather than left to the schema, so an unverifiable season never
 * reaches the table. {@code last_verified_at} is stored as the UTC start of the verified day.
 *
 * <p>Validation and persistence are deliberately separated: every row is validated first and all its failures are
 * collected, invalid rows are reported in the {@link SaleSeasonImportReport}, and the valid rows are upserted in one
 * transaction under the offer-import advisory lock. A database failure rolls the whole write back; an invalid row
 * never touches an existing row with the same key.
 */
@Service
public class SaleSeasonImportService {

    private static final List<String> REQUIRED_COLUMNS = List.of(
        "season_key",
        "name_en",
        "start_date",
        "end_date",
        "region",
        "confidence",
        "source_url",
        "last_verified_at"
    );

    private static final String UPSERT_SQL = """
    INSERT INTO sale_season (key, name_en, name_ar, start_date, end_date, region, confidence, source_url, last_verified_at, notes)
    VALUES (:key, :nameEn, :nameAr, :startDate, :endDate, :region, :confidence, :sourceUrl, :lastVerifiedAt, :notes)
    ON CONFLICT (key) DO UPDATE SET
        name_en = EXCLUDED.name_en,
        name_ar = EXCLUDED.name_ar,
        start_date = EXCLUDED.start_date,
        end_date = EXCLUDED.end_date,
        region = EXCLUDED.region,
        confidence = EXCLUDED.confidence,
        source_url = EXCLUDED.source_url,
        last_verified_at = EXCLUDED.last_verified_at,
        notes = EXCLUDED.notes
    RETURNING (xmax = 0) AS inserted
    """;

    private final LifecycleLockRepository locks;
    private final DatabaseClient db;
    private final TransactionalOperator tx;

    public SaleSeasonImportService(LifecycleLockRepository locks, DatabaseClient db, TransactionalOperator tx) {
        this.locks = locks;
        this.db = db;
        this.tx = tx;
    }

    public Mono<SaleSeasonImportReport> importSeasons(Path csvPath) {
        // One run at a time across every instance, under the same advisory lock the offer import takes: the whole
        // read-validate-upsert pass holds the session lock, released on completion, error or cancellation.
        return Mono.usingWhen(locks.acquire(LifecycleLockRepository.IMPORT_LOCK_KEY), lock -> importUnderLock(csvPath), locks::release);
    }

    private Mono<SaleSeasonImportReport> importUnderLock(Path csvPath) {
        return Mono.fromCallable(() -> parse(csvPath))
            .subscribeOn(Schedulers.boundedElastic())
            .flatMap(run ->
                tx
                    .transactional(
                        Flux.fromIterable(run.valid)
                            .concatMap(season -> upsert(season, run))
                            .then()
                    )
                    .then(Mono.fromSupplier(run::report))
            );
    }

    private Run parse(Path csvPath) {
        CsvTable table;
        try {
            table = CsvTable.read(csvPath);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + csvPath, e);
        }
        requireColumns(table.headers(), csvPath);
        Run run = new Run();
        for (CsvRow row : table.rows()) {
            run.rowsRead++;
            ValidSeason valid = validate(row, run);
            if (valid != null) {
                run.valid.add(valid);
            }
        }
        return run;
    }

    /**
     * Refuses a file whose header row does not describe the sale-season contract. The optional {@code name_ar} and
     * {@code notes} columns may be absent (they then read as empty); everything the table needs to be honest is
     * required.
     */
    private static void requireColumns(List<String> headers, Path csvPath) {
        List<String> missing = REQUIRED_COLUMNS.stream()
            .filter(column -> !headers.contains(column))
            .toList();
        if (!missing.isEmpty()) {
            throw new SaleSeasonCsvFormatException(csvPath.getFileName() + " is missing required columns: " + String.join(", ", missing));
        }
    }

    private ValidSeason validate(CsvRow row, Run run) {
        List<String> reasons = new ArrayList<>();
        String key = text(row, "season_key");
        if (key == null) {
            reasons.add("season_key is required");
        }
        String nameEn = text(row, "name_en");
        if (nameEn == null) {
            reasons.add("name_en is required");
        }
        LocalDate startDate = date(row, "start_date", reasons);
        LocalDate endDate = date(row, "end_date", reasons);
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            reasons.add("end_date must not be before start_date");
        }
        String region = text(row, "region");
        if (region == null) {
            reasons.add("region is required");
        }
        OfferConfidence confidence = confidence(row, reasons);
        String sourceUrl = sourceUrl(row, reasons);
        Instant lastVerifiedAt = lastVerifiedAt(row, reasons);
        if (!reasons.isEmpty()) {
            run.reject(row.rowNumber(), key, reasons);
            return null;
        }
        String nameAr = text(row, "name_ar");
        if (nameAr == null) {
            run.warn(WarningCode.MISSING_ARABIC);
        }
        return new ValidSeason(key, nameEn, nameAr, startDate, endDate, region, confidence, sourceUrl, lastVerifiedAt, text(row, "notes"));
    }

    private static OfferConfidence confidence(CsvRow row, List<String> reasons) {
        String value = text(row, "confidence");
        if (value == null) {
            reasons.add("confidence is required");
            return null;
        }
        try {
            return OfferConfidence.valueOf(value);
        } catch (IllegalArgumentException e) {
            reasons.add("confidence must be one of HIGH, MEDIUM, LOW, got '" + value + "'");
            return null;
        }
    }

    private static String sourceUrl(CsvRow row, List<String> reasons) {
        String value = text(row, "source_url");
        if (value == null) {
            reasons.add("source_url is required");
            return null;
        }
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            boolean httpScheme = scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
            if (!httpScheme || uri.getHost() == null || uri.getHost().isBlank()) {
                reasons.add("source_url must be an http(s) URL with a host: '" + value + "'");
                return null;
            }
            return uri.toString();
        } catch (IllegalArgumentException e) {
            reasons.add("source_url must be an http(s) URL with a host: '" + value + "'");
            return null;
        }
    }

    private static Instant lastVerifiedAt(CsvRow row, List<String> reasons) {
        String value = text(row, "last_verified_at");
        if (value == null) {
            reasons.add("last_verified_at is required");
            return null;
        }
        try {
            return LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeParseException e) {
            reasons.add("last_verified_at is not a valid ISO date: '" + value + "'");
            return null;
        }
    }

    private static LocalDate date(CsvRow row, String column, List<String> reasons) {
        String value = text(row, column);
        if (value == null) {
            reasons.add(column + " is required");
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            reasons.add(column + " is not a valid ISO date: '" + value + "'");
            return null;
        }
    }

    private Mono<Void> upsert(ValidSeason season, Run run) {
        // `last_verified_at` is `timestamp without time zone`; binding the UTC wall clock explicitly keeps a +03
        // dev host and a UTC container storing the same value.
        LocalDateTime lastVerifiedAt = LocalDateTime.ofInstant(season.lastVerifiedAt(), ZoneOffset.UTC);
        DatabaseClient.GenericExecuteSpec spec = db
            .sql(UPSERT_SQL)
            .bind("key", season.key())
            .bind("nameEn", season.nameEn())
            .bind("startDate", season.startDate())
            .bind("endDate", season.endDate())
            .bind("region", season.region())
            .bind("confidence", season.confidence().name())
            .bind("sourceUrl", season.sourceUrl())
            .bind("lastVerifiedAt", lastVerifiedAt);
        spec = bindNullable(spec, "nameAr", season.nameAr(), String.class);
        spec = bindNullable(spec, "notes", season.notes(), String.class);
        return spec
            .map((row, metadata) -> Boolean.TRUE.equals(row.get("inserted", Boolean.class)))
            .one()
            .doOnNext(inserted -> {
                if (inserted) {
                    run.created++;
                } else {
                    run.updated++;
                }
            })
            .then();
    }

    private static <T> DatabaseClient.GenericExecuteSpec bindNullable(
        DatabaseClient.GenericExecuteSpec spec,
        String name,
        T value,
        Class<T> type
    ) {
        return value == null ? spec.bindNull(name, type) : spec.bind(name, value);
    }

    private static String text(CsvRow row, String column) {
        String value = row.get(column).trim();
        return value.isEmpty() ? null : value;
    }

    private record ValidSeason(
        String key,
        String nameEn,
        String nameAr,
        LocalDate startDate,
        LocalDate endDate,
        String region,
        OfferConfidence confidence,
        String sourceUrl,
        Instant lastVerifiedAt,
        String notes
    ) {}

    /** Mutable tally for one run; the pipeline is sequential, so no synchronisation is needed. */
    private static final class Run {

        private int rowsRead;
        private int created;
        private int updated;
        private final List<ValidSeason> valid = new ArrayList<>();
        private final List<SaleSeasonRowRejection> rejections = new ArrayList<>();
        private final Map<WarningCode, Integer> warnings = new EnumMap<>(WarningCode.class);

        void reject(int rowNumber, String seasonKey, List<String> reasons) {
            rejections.add(new SaleSeasonRowRejection(rowNumber, seasonKey, List.copyOf(reasons)));
        }

        void warn(WarningCode code) {
            warnings.merge(code, 1, Integer::sum);
        }

        SaleSeasonImportReport report() {
            return new SaleSeasonImportReport(rowsRead, created, updated, rejections.size(), rejections, warnings);
        }
    }
}
