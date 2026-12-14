package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.service.importer.csv.CsvRow;
import com.okta.developer.mfg.service.importer.csv.CsvTable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The in-file identity of a curated offer translated to the reference rows the database can be asked for: a
 * {@code card_key} names an {@code (issuer, name_en)} pair and a {@code programme_key} names a programme name.
 *
 * <p>The index is read from {@code card-products.csv} and {@code membership-programmes.csv} through one parse path.
 * A configured import directory wins when it exists; otherwise the same files are read from the classpath, where the
 * build puts {@code src/main/resources/seed/} - so a jar or container resolves them without a build-time relative
 * path. If neither source resolves, loading fails loudly: an empty index would silently reject every keyed row.
 */
final class ReferenceKeyIndex {

    private static final String CARD_PRODUCTS = "card-products.csv";
    private static final String MEMBERSHIP_PROGRAMMES = "membership-programmes.csv";
    private static final String CLASSPATH_PREFIX = "seed/";

    private final Map<String, CardRef> cards;
    private final Map<String, String> programmes;

    private ReferenceKeyIndex(Map<String, CardRef> cards, Map<String, String> programmes) {
        this.cards = cards;
        this.programmes = programmes;
    }

    /**
     * @param configuredDirectory the directory {@code mfg.import.dir} names, or {@code null} when it is unset - the
     *     classpath copy of the same files is then the only source.
     */
    static ReferenceKeyIndex load(Path configuredDirectory) {
        boolean fromDirectory = configuredDirectory != null && Files.isDirectory(configuredDirectory);
        return new ReferenceKeyIndex(
            readCards(readRows(CARD_PRODUCTS, configuredDirectory, fromDirectory)),
            readProgrammes(readRows(MEMBERSHIP_PROGRAMMES, configuredDirectory, fromDirectory))
        );
    }

    Map<String, CardRef> cards() {
        return cards;
    }

    Map<String, String> programmes() {
        return programmes;
    }

    private static List<CsvRow> readRows(String fileName, Path directory, boolean fromDirectory) {
        if (fromDirectory) {
            Path file = directory.resolve(fileName);
            if (!Files.isRegularFile(file)) {
                throw new IllegalStateException(
                    "reference data '" + fileName + "' is missing from the configured import directory '" + directory + "' (" + file + ")" +
                        "; the classpath fallback 'classpath:" + CLASSPATH_PREFIX + fileName + "' is not used while the directory resolves"
                );
            }
            try {
                return CsvTable.read(file).rows();
            } catch (IOException e) {
                throw new UncheckedIOException("could not read " + file, e);
            }
        }
        String resource = CLASSPATH_PREFIX + fileName;
        try (InputStream stream = ReferenceKeyIndex.class.getResourceAsStream("/" + resource)) {
            if (stream == null) {
                throw new IllegalStateException(
                    "reference data '" + resource + "' resolves neither in a configured import directory " +
                        (directory == null ? "(mfg.import.dir is unset)" : "('" + directory + "' does not exist)") +
                        " nor on the classpath as 'classpath:" + resource + "': without it every keyed row would be rejected"
                );
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return CsvTable.read(reader).rows();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("could not read classpath:" + resource, e);
        }
    }

    private static Map<String, CardRef> readCards(List<CsvRow> rows) {
        Map<String, CardRef> cards = new LinkedHashMap<>();
        for (CsvRow row : rows) {
            String key = trimmed(row.get("card_key"));
            String issuer = trimmed(row.get("issuer"));
            String name = trimmed(row.get("name_en"));
            if (key != null && issuer != null && name != null) {
                cards.put(key, new CardRef(issuer, name));
            }
        }
        return cards;
    }

    private static Map<String, String> readProgrammes(List<CsvRow> rows) {
        Map<String, String> programmes = new LinkedHashMap<>();
        for (CsvRow row : rows) {
            String key = trimmed(row.get("programme_key"));
            String name = trimmed(row.get("name_en"));
            if (key != null && name != null) {
                programmes.put(key, name);
            }
        }
        return programmes;
    }

    private static String trimmed(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    record CardRef(String issuer, String name) {}
}
