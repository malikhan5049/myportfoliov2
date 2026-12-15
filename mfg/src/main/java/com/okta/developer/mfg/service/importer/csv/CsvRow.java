package com.okta.developer.mfg.service.importer.csv;

import java.util.Map;

/**
 * One CSV data row: its cells addressed by column name. A cell that is empty, or a column the file does not
 * carry, reads as the empty string so a column added to the contract later cannot crash a run.
 *
 * @param rowNumber 1-based data row number, the header row excluded.
 * @param cells the row's cells, keyed by header name, in the file's column order.
 */
public record CsvRow(int rowNumber, Map<String, String> cells) {
    public String get(String column) {
        String value = cells.get(column);
        return value == null ? "" : value;
    }
}
