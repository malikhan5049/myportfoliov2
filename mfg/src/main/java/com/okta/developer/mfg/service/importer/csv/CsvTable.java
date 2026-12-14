package com.okta.developer.mfg.service.importer.csv;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

/**
 * RFC 4180 reader for a UTF-8 CSV file with a header row. Headers, rows and 1-based data row numbers, nothing
 * else: no domain knowledge lives here. A leading byte-order mark is stripped from the first header name, every
 * cell is stored verbatim (trimming is the caller's job), and a pipe-separated list stays one cell.
 */
public final class CsvTable {

    private static final char BYTE_ORDER_MARK = '\uFEFF';

    private final List<String> headers;
    private final List<CsvRow> rows;

    private CsvTable(List<String> headers, List<CsvRow> rows) {
        this.headers = Collections.unmodifiableList(headers);
        this.rows = Collections.unmodifiableList(rows);
    }

    public static CsvTable read(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return read(reader);
        }
    }

    public static CsvTable read(Reader reader) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setIgnoreEmptyLines(true).get();
        try (CSVParser parser = format.parse(reader)) {
            List<String> headers = new ArrayList<>();
            for (String header : parser.getHeaderNames()) {
                headers.add(stripByteOrderMark(header));
            }
            List<CsvRow> rows = new ArrayList<>();
            int rowNumber = 0;
            for (CSVRecord record : parser) {
                rowNumber++;
                Map<String, String> cells = new LinkedHashMap<>();
                for (int i = 0; i < headers.size(); i++) {
                    String value = i < record.size() ? record.get(i) : "";
                    cells.put(headers.get(i), value == null ? "" : value);
                }
                rows.add(new CsvRow(rowNumber, Collections.unmodifiableMap(cells)));
            }
            return new CsvTable(headers, rows);
        }
    }

    private static String stripByteOrderMark(String header) {
        if (!header.isEmpty() && header.charAt(0) == BYTE_ORDER_MARK) {
            return header.substring(1);
        }
        return header;
    }

    public List<String> headers() {
        return headers;
    }

    public List<CsvRow> rows() {
        return rows;
    }
}
