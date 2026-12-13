package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A CommitmentItem.
 */
@Table("commitment_item")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class CommitmentItem implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @Column("planned_amount")
    private BigDecimal plannedAmount;

    @Column("outcome")
    private String outcome;

    @Column("resolved_at")
    private Instant resolvedAt;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "itemses" }, allowSetters = true)
    private Commitment commitment;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(
        value = { "merchant", "branch", "windowses", "eligibilityRuleses", "commitmentItemses", "savingsEventses" },
        allowSetters = true
    )
    private Offer offer;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "commitmentItem", "offer" }, allowSetters = true)
    private Set<SavingsEvent> savingsEventses = new HashSet<>();

    @Column("commitment_id")
    private Long commitmentId;

    @Column("offer_id")
    private Long offerId;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public CommitmentItem id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public BigDecimal getPlannedAmount() {
        return this.plannedAmount;
    }

    public CommitmentItem plannedAmount(BigDecimal plannedAmount) {
        this.setPlannedAmount(plannedAmount);
        return this;
    }

    public void setPlannedAmount(BigDecimal plannedAmount) {
        this.plannedAmount = plannedAmount;
    }

    public String getOutcome() {
        return this.outcome;
    }

    public CommitmentItem outcome(String outcome) {
        this.setOutcome(outcome);
        return this;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }

    public Instant getResolvedAt() {
        return this.resolvedAt;
    }

    public CommitmentItem resolvedAt(Instant resolvedAt) {
        this.setResolvedAt(resolvedAt);
        return this;
    }

    public void setResolvedAt(Instant resolvedAt) {
        this.resolvedAt = resolvedAt;
    }

    public Commitment getCommitment() {
        return this.commitment;
    }

    public void setCommitment(Commitment commitment) {
        this.commitment = commitment;
        this.commitmentId = commitment != null ? commitment.getId() : null;
    }

    public CommitmentItem commitment(Commitment commitment) {
        this.setCommitment(commitment);
        return this;
    }

    public Offer getOffer() {
        return this.offer;
    }

    public void setOffer(Offer offer) {
        this.offer = offer;
        this.offerId = offer != null ? offer.getId() : null;
    }

    public CommitmentItem offer(Offer offer) {
        this.setOffer(offer);
        return this;
    }

    public Set<SavingsEvent> getSavingsEventses() {
        return this.savingsEventses;
    }

    public void setSavingsEventses(Set<SavingsEvent> savingsEvents) {
        if (this.savingsEventses != null) {
            this.savingsEventses.forEach(i -> i.setCommitmentItem(null));
        }
        if (savingsEvents != null) {
            savingsEvents.forEach(i -> i.setCommitmentItem(this));
        }
        this.savingsEventses = savingsEvents;
    }

    public CommitmentItem savingsEventses(Set<SavingsEvent> savingsEvents) {
        this.setSavingsEventses(savingsEvents);
        return this;
    }

    public CommitmentItem addSavingsEvents(SavingsEvent savingsEvent) {
        this.savingsEventses.add(savingsEvent);
        savingsEvent.setCommitmentItem(this);
        return this;
    }

    public CommitmentItem removeSavingsEvents(SavingsEvent savingsEvent) {
        this.savingsEventses.remove(savingsEvent);
        savingsEvent.setCommitmentItem(null);
        return this;
    }

    public Long getCommitmentId() {
        return this.commitmentId;
    }

    public void setCommitmentId(Long commitment) {
        this.commitmentId = commitment;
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
        if (!(o instanceof CommitmentItem)) {
            return false;
        }
        return getId() != null && getId().equals(((CommitmentItem) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "CommitmentItem{" +
            "id=" + getId() +
            ", plannedAmount=" + getPlannedAmount() +
            ", outcome='" + getOutcome() + "'" +
            ", resolvedAt='" + getResolvedAt() + "'" +
            "}";
    }
}
