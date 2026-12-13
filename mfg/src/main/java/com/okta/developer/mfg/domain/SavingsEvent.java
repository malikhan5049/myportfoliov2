package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.okta.developer.mfg.domain.enumeration.SavingsGrade;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A SavingsEvent.
 */
@Table("savings_event")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class SavingsEvent implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("user_key")
    private String userKey;

    @NotNull
    @Column("amount")
    private BigDecimal amount;

    @NotNull
    @Column("grade")
    private SavingsGrade grade;

    @Column("evidence_ref")
    private String evidenceRef;

    @NotNull
    @Column("occurred_at")
    private Instant occurredAt;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "commitment", "offer", "savingsEventses" }, allowSetters = true)
    private CommitmentItem commitmentItem;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(
        value = { "merchant", "branch", "windowses", "eligibilityRuleses", "commitmentItemses", "savingsEventses" },
        allowSetters = true
    )
    private Offer offer;

    @Column("commitment_item_id")
    private Long commitmentItemId;

    @Column("offer_id")
    private Long offerId;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public SavingsEvent id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return this.userKey;
    }

    public SavingsEvent userKey(String userKey) {
        this.setUserKey(userKey);
        return this;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public BigDecimal getAmount() {
        return this.amount;
    }

    public SavingsEvent amount(BigDecimal amount) {
        this.setAmount(amount);
        return this;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public SavingsGrade getGrade() {
        return this.grade;
    }

    public SavingsEvent grade(SavingsGrade grade) {
        this.setGrade(grade);
        return this;
    }

    public void setGrade(SavingsGrade grade) {
        this.grade = grade;
    }

    public String getEvidenceRef() {
        return this.evidenceRef;
    }

    public SavingsEvent evidenceRef(String evidenceRef) {
        this.setEvidenceRef(evidenceRef);
        return this;
    }

    public void setEvidenceRef(String evidenceRef) {
        this.evidenceRef = evidenceRef;
    }

    public Instant getOccurredAt() {
        return this.occurredAt;
    }

    public SavingsEvent occurredAt(Instant occurredAt) {
        this.setOccurredAt(occurredAt);
        return this;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    public CommitmentItem getCommitmentItem() {
        return this.commitmentItem;
    }

    public void setCommitmentItem(CommitmentItem commitmentItem) {
        this.commitmentItem = commitmentItem;
        this.commitmentItemId = commitmentItem != null ? commitmentItem.getId() : null;
    }

    public SavingsEvent commitmentItem(CommitmentItem commitmentItem) {
        this.setCommitmentItem(commitmentItem);
        return this;
    }

    public Offer getOffer() {
        return this.offer;
    }

    public void setOffer(Offer offer) {
        this.offer = offer;
        this.offerId = offer != null ? offer.getId() : null;
    }

    public SavingsEvent offer(Offer offer) {
        this.setOffer(offer);
        return this;
    }

    public Long getCommitmentItemId() {
        return this.commitmentItemId;
    }

    public void setCommitmentItemId(Long commitmentItem) {
        this.commitmentItemId = commitmentItem;
    }

    public Long getOfferId() {
        return this.offerId;
    }

    public void setOfferId(Long offer) {
        this.offerId = offer;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SavingsEvent)) {
            return false;
        }
        return getId() != null && getId().equals(((SavingsEvent) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "SavingsEvent{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", amount=" + getAmount() +
            ", grade='" + getGrade() + "'" +
            ", evidenceRef='" + getEvidenceRef() + "'" +
            ", occurredAt='" + getOccurredAt() + "'" +
            "}";
    }
}
