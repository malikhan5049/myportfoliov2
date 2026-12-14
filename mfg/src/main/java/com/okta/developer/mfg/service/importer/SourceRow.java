package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.SourceTier;
import java.util.List;

/**
 * The outcome of reading one row from a {@link SourceAdapter}: either a typed draft ready to upsert, or the
 * reasons the row was rejected. A rejected row never reaches the database.
 */
public sealed interface SourceRow permits SourceRow.Valid, SourceRow.Rejected {
    /** 1-based data row number, the header row excluded, so a rejection can be reported back to the file. */
    int rowNumber();

    record Valid(int rowNumber, OfferDraft draft) implements SourceRow {}

    /**
     * @param sourceTier the tier the row declared, or {@code null} when the token itself was unparseable: a
     *                   rejected row is still a row of the file, so a tier it can be attributed to must protect its
     *                   key from withdrawal
     */
    record Rejected(int rowNumber, String offerKey, SourceTier sourceTier, List<String> reasons) implements SourceRow {
        public Rejected {
            reasons = List.copyOf(reasons);
        }
    }
}
