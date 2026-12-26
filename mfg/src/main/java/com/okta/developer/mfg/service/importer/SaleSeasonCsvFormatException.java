package com.okta.developer.mfg.service.importer;

/**
 * Thrown when a file does not describe the sale-season contract at all - its header row is missing required
 * columns.
 *
 * <p>It is deliberately distinct from a per-row rejection: a row the importer refuses is reported in the
 * {@link SaleSeasonImportReport}, but a file whose columns are wrong cannot be read row by row, and reporting every
 * row as "season_key is required" would hide the real cause. The HTTP layer maps this to a 400.
 */
public class SaleSeasonCsvFormatException extends RuntimeException {

    public SaleSeasonCsvFormatException(String message) {
        super(message);
    }
}
