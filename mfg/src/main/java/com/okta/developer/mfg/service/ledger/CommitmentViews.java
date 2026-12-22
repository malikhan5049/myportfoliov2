package com.okta.developer.mfg.service.ledger;

import com.okta.developer.mfg.domain.enumeration.CommitmentKind;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** API views for a user's commitments and their nested items. */
public final class CommitmentViews {

    private CommitmentViews() {}

    public record CommitmentView(
        Long id,
        CommitmentKind kind,
        String status,
        String city,
        BigDecimal budgetAmount,
        Instant startsAt,
        Instant deadline,
        List<CommitmentItemView> items
    ) {}

    public record CommitmentItemView(
        Long id,
        Long offerId,
        BigDecimal plannedAmount,
        String outcome,
        Instant resolvedAt
    ) {}
}
