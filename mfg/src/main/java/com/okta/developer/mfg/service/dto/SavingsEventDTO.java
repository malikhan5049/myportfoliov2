package com.okta.developer.mfg.service.dto;

import com.okta.developer.mfg.domain.enumeration.SavingsGrade;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.SavingsEvent} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class SavingsEventDTO implements Serializable {

    private Long id;

    @NotNull
    private String userKey;

    @NotNull
    private BigDecimal amount;

    @NotNull
    private SavingsGrade grade;

    private String evidenceRef;

    @NotNull
    private Instant occurredAt;

    private CommitmentItemDTO commitmentItem;

    private OfferDTO offer;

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

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public SavingsGrade getGrade() {
        return grade;
    }

    public void setGrade(SavingsGrade grade) {
        this.grade = grade;
    }

    public String getEvidenceRef() {
        return evidenceRef;
    }

    public void setEvidenceRef(String evidenceRef) {
        this.evidenceRef = evidenceRef;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    public CommitmentItemDTO getCommitmentItem() {
        return commitmentItem;
    }

    public void setCommitmentItem(CommitmentItemDTO commitmentItem) {
        this.commitmentItem = commitmentItem;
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
        if (!(o instanceof SavingsEventDTO)) {
            return false;
        }

        SavingsEventDTO savingsEventDTO = (SavingsEventDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, savingsEventDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "SavingsEventDTO{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", amount=" + getAmount() +
            ", grade='" + getGrade() + "'" +
            ", evidenceRef='" + getEvidenceRef() + "'" +
            ", occurredAt='" + getOccurredAt() + "'" +
            ", commitmentItem=" + getCommitmentItem() +
            ", offer=" + getOffer() +
            "}";
    }
}
