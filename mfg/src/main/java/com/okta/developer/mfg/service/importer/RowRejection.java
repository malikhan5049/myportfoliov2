package com.okta.developer.mfg.service.importer;

import java.util.List;

/**
 * One CSV row the importer refused to persist, with every reason it was refused. The row number is the 1-based
 * data row number (header excluded) of the file it came from; {@code offerKey} carries the row's natural key
 * (the {@code offer_key}, {@code branch_key}, {@code card_key} or {@code programme_key} the file names).
 */
public record RowRejection(int rowNumber, String offerKey, List<String> reasons) {}
