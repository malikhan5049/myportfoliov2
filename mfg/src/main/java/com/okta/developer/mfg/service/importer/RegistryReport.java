package com.okta.developer.mfg.service.importer;

import java.util.List;

/**
 * What one reference-data import run did. The four counts are the rows the run accepted (merchants counted once
 * per distinct slug), not table totals: a second run over the same directory reports the same numbers because the
 * natural keys upsert instead of duplicating.
 */
public record RegistryReport(
    int merchants,
    int branches,
    int cardProducts,
    int programmes,
    int rejected,
    List<RowRejection> rejections
) {}
