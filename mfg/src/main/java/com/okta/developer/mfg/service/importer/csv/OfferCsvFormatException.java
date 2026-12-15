package com.okta.developer.mfg.service.importer.csv;

/**
 * Thrown when a file does not describe the offer contract at all - its header row is missing required columns.
 *
 * <p>It is deliberately distinct from a per-row rejection: a row the adapter refuses is reported in the
 * {@code ImportReport}, but a file whose columns are wrong cannot be read row by row, and reporting every row as
 * "offer_key is required" would hide the real cause. The HTTP layer maps this to a 400.
 */
public class OfferCsvFormatException extends RuntimeException {

    public OfferCsvFormatException(String message) {
        super(message);
    }
}
