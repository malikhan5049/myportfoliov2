package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * The curated city registry shipped as {@code /seed/cities.csv}. It is the single allowlist of city names
 * accepted by the seed importer and the source of the coordinates used to place offers within a city.
 */
@Component
public final class CityRegistry {

    private static final String RESOURCE = "/seed/cities.csv";

    private static final List<String> REQUIRED_COLUMNS = List.of(
        "city_key",
        "name_en",
        "name_ar",
        "latitude",
        "longitude",
        "region"
    );

    private static final double MIN_LATITUDE = 16d;
    private static final double MAX_LATITUDE = 33d;
    private static final double MIN_LONGITUDE = 34d;
    private static final double MAX_LONGITUDE = 56d;

    public record City(String key, String nameEn, String nameAr, double latitude, double longitude, String region) {}

    private final List<City> cities;
    private final Map<String, City> byKey;
    private final Map<String, City> byNameEn;

    public CityRegistry() {
        this(load());
    }

    private CityRegistry(CityRegistry loaded) {
        this(loaded.cities, loaded.byKey, loaded.byNameEn);
    }

    private CityRegistry(List<City> cities, Map<String, City> byKey, Map<String, City> byNameEn) {
        this.cities = List.copyOf(cities);
        this.byKey = Collections.unmodifiableMap(new LinkedHashMap<>(byKey));
        this.byNameEn = Collections.unmodifiableMap(new LinkedHashMap<>(byNameEn));
    }

    public static CityRegistry load() {
        InputStream stream = CityRegistry.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            throw new IllegalStateException("Missing classpath resource " + RESOURCE);
        }
        try (Reader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return from(CsvTable.read(reader));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read classpath resource " + RESOURCE, e);
        }
    }

    public static CityRegistry load(Path csv) {
        try {
            return from(CsvTable.read(csv));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read city registry " + csv, e);
        }
    }

    private static CityRegistry from(CsvTable table) {
        List<String> headers = table.headers();
        List<String> missing = REQUIRED_COLUMNS.stream().filter(column -> !headers.contains(column)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("cities.csv is missing required column(s): " + String.join(", ", missing));
        }
        List<City> cities = new ArrayList<>();
        Map<String, City> byKey = new LinkedHashMap<>();
        Map<String, City> byNameEn = new LinkedHashMap<>();
        for (CsvRow row : table.rows()) {
            String key = requiredText(row, "city_key");
            String nameEn = requiredText(row, "name_en");
            String nameAr = requiredText(row, "name_ar");
            double latitude = coordinate(row, "latitude", MIN_LATITUDE, MAX_LATITUDE);
            double longitude = coordinate(row, "longitude", MIN_LONGITUDE, MAX_LONGITUDE);
            String region = requiredText(row, "region");
            City city = new City(key, nameEn, nameAr, latitude, longitude, region);
            if (byKey.containsKey(key)) {
                throw new IllegalArgumentException("cities.csv has duplicate city_key '" + key + "'");
            }
            if (byNameEn.containsKey(nameEn)) {
                throw new IllegalArgumentException("cities.csv has duplicate name_en '" + nameEn + "'");
            }
            byKey.put(key, city);
            byNameEn.put(nameEn, city);
            cities.add(city);
        }
        return new CityRegistry(cities, byKey, byNameEn);
    }

    private static String requiredText(CsvRow row, String column) {
        String value = row.get(column).trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("cities.csv row " + row.rowNumber() + " has blank " + column);
        }
        return value;
    }

    private static double coordinate(CsvRow row, String column, double min, double max) {
        String raw = requiredText(row, column);
        double value;
        try {
            value = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                "cities.csv row " + row.rowNumber() + " has non-numeric " + column + ": '" + raw + "'",
                e
            );
        }
        if (!(value >= min && value <= max)) {
            throw new IllegalArgumentException(
                "cities.csv row " + row.rowNumber() + " has out-of-range " + column + ": " + value
            );
        }
        return value;
    }

    public List<City> cities() {
        return cities;
    }

    public Optional<City> byKey(String key) {
        return key == null ? Optional.empty() : Optional.ofNullable(byKey.get(key.trim()));
    }

    public Optional<City> byNameEn(String nameEn) {
        return nameEn == null ? Optional.empty() : Optional.ofNullable(byNameEn.get(nameEn.trim()));
    }

    public boolean isValidNameEn(String nameEn) {
        return nameEn != null && byNameEn.containsKey(nameEn.trim());
    }
}
