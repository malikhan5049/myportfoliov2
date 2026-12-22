package com.okta.developer.mfg.service.ledger;

import com.okta.developer.mfg.domain.enumeration.SavingsGrade;
import com.okta.developer.mfg.service.ledger.CommitmentViews.CommitmentItemView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** API views for confirmation results, the savings ledger and bounded credits. */
public final class LedgerViews {

    private LedgerViews() {}

    public record SavingsEventView(
        Long id,
        Long commitmentItemId,
        Long offerId,
        BigDecimal amount,
        SavingsGrade grade,
        Instant occurredAt
    ) {}

    public record LedgerResponse(BigDecimal totalSaved, List<SavingsEventView> events, CreditSummary credits) {}

    public record CreditSummary(
        int countingConfirmations,
        int selfReportedCounted,
        long mapSessionCredits,
        long routeSearchCredits
    ) {}

    public record ConfirmResponse(CommitmentItemView item, SavingsEventView savingsEvent) {}
}
