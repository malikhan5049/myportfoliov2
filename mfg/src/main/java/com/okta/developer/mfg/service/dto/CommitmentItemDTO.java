package com.okta.developer.mfg.service.dto;

import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.CommitmentItem} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class CommitmentItemDTO implements Serializable {

    private Long id;

    private BigDecimal plannedAmount;

    private String outcome;

    private Instant resolvedAt;

    @NotNull
    private CommitmentDTO commitment;

    private OfferDTO offer;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public BigDecimal getPlannedAmount() {
        return plannedAmount;
    }

    public void setPlannedAmount(BigDecimal plannedAmount) {
        this.plannedAmount = plannedAmount;
    }

    public String getOutcome() {
        return outcome;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public void setResolvedAt(Instant resolvedAt) {
        this.resolvedAt = resolvedAt;
    }

    public CommitmentDTO getCommitment() {
        return commitment;
    }

    public void setCommitment(CommitmentDTO commitment) {
        this.commitment = commitment;
    }

    public OfferDTO getOffer() {
        return offer;
    }

    public void setOffer(OfferDTO offer) {
        this.offer = offer;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CommitmentItemDTO)) {
            return false;
        }

        CommitmentItemDTO commitmentItemDTO = (CommitmentItemDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, commitmentItemDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "CommitmentItemDTO{" +
            "id=" + getId() +
            ", plannedAmount=" + getPlannedAmount() +
            ", outcome='" + getOutcome() + "'" +
            ", resolvedAt='" + getResolvedAt() + "'" +
            ", commitment=" + getCommitment() +
            ", offer=" + getOffer() +
            "}";
    }
}
