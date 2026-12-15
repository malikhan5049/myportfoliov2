package com.okta.developer.mfg.service.importer.csv;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.service.importer.OfferDraft;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import com.okta.developer.mfg.service.importer.SourceRow;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import reactor.core.publisher.Flux;

/**
 * Reads one `offers.csv` file into {@link SourceRow}s. Every rejection reason is decided here, and a row collects
 * all its failures rather than stopping at the first, so one run reports the whole row.
 *
 * <p>Enum tokens are matched case-sensitively against the generated enumerations: a lowercase token is an
 * {@code unknown <column> '<value>'} rejection, never a silent fallback. `card_keys` and `days_of_week` are pipe
 * lists; a blank cell becomes {@code null} (or an empty list) so an empty Arabic column cannot turn into text.
 */
public final class CsvOfferSourceAdapter implements SourceAdapter {

    private static final Set<String> DAYS_OF_WEEK = Set.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");
    private static final String LIST_SEPARATOR = "\\|";

    /**
     * The CSV columns this adapter reads, derived from {@link OfferDraft}'s components rather than written out
     * again: the draft is the contract every cell lands in, so a component added there demands the matching
     * {@code snake_case} column instead of silently degrading a whole file into per-row rejections.
     */
    private static final List<String> REQUIRED_COLUMNS = Arrays.stream(OfferDraft.class.getRecordComponents())
        .map(RecordComponent::getName)
        .map(CsvOfferSourceAdapter::snakeCase)
        .toList();

    private final Path offersCsv;

    public CsvOfferSourceAdapter(Path offersCsv) {
        this.offersCsv = offersCsv;
    }

    @Override
    public Flux<SourceRow> fetch() {
        return Flux.defer(() -> Flux.fromIterable(parse()));
    }

    private List<SourceRow> parse() {
        try {
            CsvTable table = CsvTable.read(offersCsv);
            requireColumns(table.headers());
            List<CsvRow> rows = table.rows();
            List<SourceRow> sourceRows = new ArrayList<>(rows.size());
            for (CsvRow row : rows) {
                sourceRows.add(readRow(row));
            }
            return sourceRows;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + offersCsv, e);
        }
    }

    /**
     * Refuses a file whose header row does not describe the offer contract, which is what a user uploading the
     * wrong spreadsheet produces. A file with no header row at all is a legitimate empty import and yields no
     * rows rather than an error.
     */
    private void requireColumns(List<String> headers) {
        if (headers.isEmpty()) {
            return;
        }
        List<String> missing = REQUIRED_COLUMNS.stream()
            .filter(column -> !headers.contains(column))
            .toList();
        if (!missing.isEmpty()) {
            throw new OfferCsvFormatException(offersCsv.getFileName() + " is missing required columns: " + String.join(", ", missing));
        }
    }

    private static String snakeCase(String componentName) {
        StringBuilder column = new StringBuilder(componentName.length() + 4);
        for (char character : componentName.toCharArray()) {
            if (Character.isUpperCase(character)) {
                column.append('_').append(Character.toLowerCase(character));
            } else {
                column.append(character);
            }
        }
        return column.toString();
    }

    private static SourceRow readRow(CsvRow row) {
        List<String> reasons = new ArrayList<>();

        String offerKey = text(row, "offer_key");
        if (offerKey == null) {
            reasons.add("offer_key is required");
        }
        // Checked here rather than left to the schema: an empty slug violates `merchant NOT NULL slug` inside the
        // stream and aborts the whole run mid-file, and an offer with no English title would be imported ACTIVE
        // and untitled.
        String merchantSlug = text(row, "merchant_slug");
        if (merchantSlug == null) {
            reasons.add("merchant_slug is required");
        }
        String merchantNameEn = text(row, "merchant_name_en");
        if (merchantNameEn == null) {
            reasons.add("merchant_name_en is required");
        }
        String titleEn = text(row, "title_en");
        if (titleEn == null) {
            reasons.add("title_en is required");
        }
        SourceTier sourceTier = enumValue(SourceTier.class, row, "source_tier", true, reasons);

        URI sourceUrl = null;
        String sourceUrlText = text(row, "source_url");
        if (sourceUrlText == null) {
            reasons.add("source_url is required");
        } else {
            try {
                sourceUrl = URI.create(sourceUrlText);
            } catch (IllegalArgumentException e) {
                reasons.add("'" + sourceUrlText + "' is not a valid url");
            }
        }

        LocalDate lastVerifiedAt = null;
        String lastVerifiedText = text(row, "last_verified_at");
        if (lastVerifiedText == null) {
            reasons.add("last_verified_at is required");
        } else {
            lastVerifiedAt = date(lastVerifiedText, reasons);
        }

        String latitudeText = text(row, "latitude");
        String longitudeText = text(row, "longitude");
        Double latitude = decimal(latitudeText, reasons);
        Double longitude = decimal(longitudeText, reasons);
        String city = text(row, "city");
        if ((latitude != null) != (longitude != null)) {
            reasons.add("latitude and longitude must both be present or both be empty");
        } else if (latitude != null && city == null) {
            reasons.add("city required when latitude/longitude are present");
        }

        EligibilityKind eligibilityKind = enumValue(EligibilityKind.class, row, "eligibility_kind", false, reasons);
        String programmeKey = text(row, "programme_key");
        if (eligibilityKind == EligibilityKind.PROGRAMME && programmeKey == null) {
            reasons.add("programme_key required when eligibility_kind = PROGRAMME");
        }

        List<String> daysOfWeek = list(row, "days_of_week");
        for (String day : daysOfWeek) {
            if (!DAYS_OF_WEEK.contains(day)) {
                reasons.add("days_of_week token '" + day + "' is not MON..SUN");
            }
        }

        OfferDraft draft = new OfferDraft(
            offerKey,
            sourceTier,
            sourceUrl,
            lastVerifiedAt,
            merchantSlug,
            merchantNameEn,
            text(row, "merchant_name_ar"),
            enumValue(OfferCategory.class, row, "category", true, reasons),
            enumValue(OfferChannel.class, row, "channel", true, reasons),
            titleEn,
            text(row, "title_ar"),
            text(row, "summary_en"),
            text(row, "summary_ar"),
            enumValue(OfferCondition.class, row, "condition", false, reasons),
            decimalBigDecimal(text(row, "price_sar"), reasons),
            decimalBigDecimal(text(row, "original_price_sar"), reasons),
            city,
            text(row, "address_en"),
            text(row, "address_ar"),
            latitude,
            longitude,
            text(row, "phone"),
            text(row, "website"),
            text(row, "app_url"),
            text(row, "deep_link"),
            eligibilityKind,
            list(row, "card_keys"),
            programmeKey,
            text(row, "eligibility_text_en"),
            text(row, "eligibility_text_ar"),
            date(text(row, "valid_from"), reasons),
            date(text(row, "valid_to"), reasons),
            daysOfWeek,
            time(text(row, "start_time"), reasons),
            time(text(row, "end_time"), reasons),
            text(row, "timezone"),
            enumValue(OfferConfidence.class, row, "confidence", false, reasons),
            text(row, "notes")
        );

        if (reasons.isEmpty()) {
            return new SourceRow.Valid(row.rowNumber(), draft);
        }
        return new SourceRow.Rejected(row.rowNumber(), offerKey, sourceTier, reasons);
    }

    private static String text(CsvRow row, String column) {
        String value = row.get(column).trim();
        return value.isEmpty() ? null : value;
    }

    private static List<String> list(CsvRow row, String column) {
        String value = text(row, column);
        if (value == null) {
            return List.of();
        }
        return Arrays.stream(value.split(LIST_SEPARATOR))
            .map(String::trim)
            .filter(token -> !token.isEmpty())
            .toList();
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, CsvRow row, String column, boolean required, List<String> reasons) {
        String value = text(row, column);
        if (value == null) {
            if (required) {
                reasons.add("unknown " + column + " ''");
            }
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            reasons.add("unknown " + column + " '" + value + "'");
            return null;
        }
    }

    private static LocalDate date(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            reasons.add("'" + value + "' is not a valid date");
            return null;
        }
    }

    private static LocalTime time(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            reasons.add("'" + value + "' is not a valid time");
            return null;
        }
    }

    private static BigDecimal decimalBigDecimal(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            reasons.add("'" + value + "' is not a valid decimal");
            return null;
        }
    }

    private static Double decimal(String value, List<String> reasons) {
        if (value == null) {
            return null;
        }
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException e) {
            reasons.add("'" + value + "' is not a valid decimal");
            return null;
        }
    }
}
