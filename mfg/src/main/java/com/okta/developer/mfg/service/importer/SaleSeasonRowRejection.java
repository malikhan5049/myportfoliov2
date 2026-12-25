package com.okta.developer.mfg.service.importer;

import java.util.List;

/**
 * One sale-season CSV row the importer refused to persist, with every reason it was refused. The row number is the
 * 1-based data row number (header excluded) of the file it came from; {@code seasonKey} carries the row's natural
 * key (the {@code season_key} the file names), or {@code null} when that cell was blank.
 */
public record SaleSeasonRowRejection(int rowNumber, String seasonKey, List<String> reasons) {
    public SaleSeasonRowRejection {
        reasons = List.copyOf(reasons);
    }
}
