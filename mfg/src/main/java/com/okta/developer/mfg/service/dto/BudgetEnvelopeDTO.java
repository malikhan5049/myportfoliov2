package com.okta.developer.mfg.service.dto;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.BudgetEnvelope} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class BudgetEnvelopeDTO implements Serializable {

    private Long id;

    @NotNull
    private String userKey;

    @NotNull
    private OfferCategory category;

    @NotNull
    private Instant periodStart;

    @NotNull
    private Instant periodEnd;

    @NotNull
    private BigDecimal amount;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return userKey;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public OfferCategory getCategory() {
        return category;
    }

    public void setCategory(OfferCategory category) {
        this.category = category;
    }

    public Instant getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(Instant periodStart) {
        this.periodStart = periodStart;
    }

    public Instant getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(Instant periodEnd) {
        this.periodEnd = periodEnd;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BudgetEnvelopeDTO)) {
            return false;
        }

        BudgetEnvelopeDTO budgetEnvelopeDTO = (BudgetEnvelopeDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, budgetEnvelopeDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "BudgetEnvelopeDTO{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", category='" + getCategory() + "'" +
            ", periodStart='" + getPeriodStart() + "'" +
            ", periodEnd='" + getPeriodEnd() + "'" +
            ", amount=" + getAmount() +
            "}";
    }
}
