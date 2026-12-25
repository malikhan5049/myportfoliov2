package com.okta.developer.mfg.service.importer;

import java.util.List;

/**
 * What one sale-season import run did. {@code rowsRead} is every data row in the file, rejected ones included;
 * {@code created} and {@code updated} split the accepted rows by whether the {@code sale_season.key} already existed;
 * {@code rejected} is the number of invalid rows, each reported in {@code rejections}.
 */
public record SaleSeasonImportReport(int rowsRead, int created, int updated, int rejected, List<SaleSeasonRowRejection> rejections) {
    public SaleSeasonImportReport {
        rejections = List.copyOf(rejections);
    }
}
