package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.SourceTier;
import java.util.List;
import java.util.Map;

/**
 * What one offer import run did. {@code rowsRead} is every row the adapter produced, rejected ones included;
 * {@code created} and {@code updated} split the accepted rows by whether the {@code (source_tier, offer_key)} pair
 * already existed; {@code withdrawnByTier} counts the rows a run withdrew per tier (Task 7 fills it, and an empty
 * map means the run withdrew nothing); {@code warnings} counts non-fatal defects by code, so a warning that a
 * hundred rows share is still one entry.
 */
public record ImportReport(
    int rowsRead,
    int created,
    int updated,
    Map<SourceTier, Integer> withdrawnByTier,
    int rejected,
    List<RowRejection> rejections,
    Map<WarningCode, Integer> warnings
) {
    public ImportReport {
        withdrawnByTier = Map.copyOf(withdrawnByTier);
        rejections = List.copyOf(rejections);
        warnings = Map.copyOf(warnings);
    }
}
