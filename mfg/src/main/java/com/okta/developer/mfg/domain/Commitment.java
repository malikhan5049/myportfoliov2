package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.okta.developer.mfg.domain.enumeration.CommitmentKind;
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
 * A Commitment.
 */
@Table("commitment")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class Commitment implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("user_key")
    private String userKey;

    @NotNull
    @Column("kind")
    private CommitmentKind kind;

    @Column("status")
    private String status;

    @Column("starts_at")
    private Instant startsAt;

    @Column("deadline")
    private Instant deadline;

    @Column("city")
    private String city;

    @Column("budget_amount")
    private BigDecimal budgetAmount;

    @Column("title")
    private String title;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "commitment", "offer", "savingsEventses" }, allowSetters = true)
    private Set<CommitmentItem> itemses = new HashSet<>();

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public Commitment id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return this.userKey;
    }

    public Commitment userKey(String userKey) {
        this.setUserKey(userKey);
        return this;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public CommitmentKind getKind() {
        return this.kind;
    }

    public Commitment kind(CommitmentKind kind) {
        this.setKind(kind);
        return this;
    }

    public void setKind(CommitmentKind kind) {
        this.kind = kind;
    }

    public String getStatus() {
        return this.status;
    }

    public Commitment status(String status) {
        this.setStatus(status);
        return this;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getStartsAt() {
        return this.startsAt;
    }

    public Commitment startsAt(Instant startsAt) {
        this.setStartsAt(startsAt);
        return this;
    }

    public void setStartsAt(Instant startsAt) {
        this.startsAt = startsAt;
    }

    public Instant getDeadline() {
        return this.deadline;
    }

    public Commitment deadline(Instant deadline) {
        this.setDeadline(deadline);
        return this;
    }

    public void setDeadline(Instant deadline) {
        this.deadline = deadline;
    }

    public String getCity() {
        return this.city;
    }

    public Commitment city(String city) {
        this.setCity(city);
        return this;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public BigDecimal getBudgetAmount() {
        return this.budgetAmount;
    }

    public Commitment budgetAmount(BigDecimal budgetAmount) {
        this.setBudgetAmount(budgetAmount);
        return this;
    }

    public void setBudgetAmount(BigDecimal budgetAmount) {
        this.budgetAmount = budgetAmount;
    }

    public String getTitle() {
        return this.title;
    }

    public Commitment title(String title) {
        this.setTitle(title);
        return this;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Set<CommitmentItem> getItemses() {
        return this.itemses;
    }

    public void setItemses(Set<CommitmentItem> commitmentItems) {
        if (this.itemses != null) {
            this.itemses.forEach(i -> i.setCommitment(null));
        }
        if (commitmentItems != null) {
            commitmentItems.forEach(i -> i.setCommitment(this));
        }
        this.itemses = commitmentItems;
    }

    public Commitment itemses(Set<CommitmentItem> commitmentItems) {
        this.setItemses(commitmentItems);
        return this;
    }

    public Commitment addItems(CommitmentItem commitmentItem) {
        this.itemses.add(commitmentItem);
        commitmentItem.setCommitment(this);
        return this;
    }

    public Commitment removeItems(CommitmentItem commitmentItem) {
        this.itemses.remove(commitmentItem);
        commitmentItem.setCommitment(null);
        return this;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Commitment)) {
            return false;
        }
        return getId() != null && getId().equals(((Commitment) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "Commitment{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", kind='" + getKind() + "'" +
            ", status='" + getStatus() + "'" +
            ", startsAt='" + getStartsAt() + "'" +
            ", deadline='" + getDeadline() + "'" +
            ", city='" + getCity() + "'" +
            ", budgetAmount=" + getBudgetAmount() +
            ", title='" + getTitle() + "'" +
            "}";
    }
}
