package com.okta.developer.mfg.service.importer;

import java.util.List;
import java.util.Map;

/**
 * What one sale-season import run did. {@code rowsRead} is every data row in the file, rejected ones included;
 * {@code created} and {@code updated} split the accepted rows by whether the {@code sale_season.key} already existed;
 * {@code rejected} is the number of invalid rows, each reported in {@code rejections}; {@code warnings} counts
 * non-fatal defects by code, so a season with a blank {@code name_ar} still imports with a null {@code name_ar} and is
 * reported under {@link WarningCode#MISSING_ARABIC}.
 */
public record SaleSeasonImportReport(
    int rowsRead,
    int created,
    int updated,
    int rejected,
    List<SaleSeasonRowRejection> rejections,
    Map<WarningCode, Integer> warnings
) {
    public SaleSeasonImportReport {
        rejections = List.copyOf(rejections);
        warnings = Map.copyOf(warnings);
    }
}
