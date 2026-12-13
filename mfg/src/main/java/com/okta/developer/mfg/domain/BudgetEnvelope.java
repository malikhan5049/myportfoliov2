package com.okta.developer.mfg.domain;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A BudgetEnvelope.
 */
@Table("budget_envelope")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class BudgetEnvelope implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("user_key")
    private String userKey;

    @NotNull
    @Column("category")
    private OfferCategory category;

    @NotNull
    @Column("period_start")
    private Instant periodStart;

    @NotNull
    @Column("period_end")
    private Instant periodEnd;

    @NotNull
    @Column("amount")
    private BigDecimal amount;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public BudgetEnvelope id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return this.userKey;
    }

    public BudgetEnvelope userKey(String userKey) {
        this.setUserKey(userKey);
        return this;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public OfferCategory getCategory() {
        return this.category;
    }

    public BudgetEnvelope category(OfferCategory category) {
        this.setCategory(category);
        return this;
    }

    public void setCategory(OfferCategory category) {
        this.category = category;
    }

    public Instant getPeriodStart() {
        return this.periodStart;
    }

    public BudgetEnvelope periodStart(Instant periodStart) {
        this.setPeriodStart(periodStart);
        return this;
    }

    public void setPeriodStart(Instant periodStart) {
        this.periodStart = periodStart;
    }

    public Instant getPeriodEnd() {
        return this.periodEnd;
    }

    public BudgetEnvelope periodEnd(Instant periodEnd) {
        this.setPeriodEnd(periodEnd);
        return this;
    }

    public void setPeriodEnd(Instant periodEnd) {
        this.periodEnd = periodEnd;
    }

    public BigDecimal getAmount() {
        return this.amount;
    }

    public BudgetEnvelope amount(BigDecimal amount) {
        this.setAmount(amount);
        return this;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BudgetEnvelope)) {
            return false;
        }
        return getId() != null && getId().equals(((BudgetEnvelope) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "BudgetEnvelope{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", category='" + getCategory() + "'" +
            ", periodStart='" + getPeriodStart() + "'" +
            ", periodEnd='" + getPeriodEnd() + "'" +
            ", amount=" + getAmount() +
            "}";
    }
}
