package com.okta.developer.mfg.domain;

import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A UsageEvent.
 */
@Table("usage_event")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class UsageEvent implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("feature")
    private String feature;

    @NotNull
    @Column("cost_units")
    private Integer costUnits;

    @NotNull
    @Column("occurred_at")
    private Instant occurredAt;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public UsageEvent id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFeature() {
        return this.feature;
    }

    public UsageEvent feature(String feature) {
        this.setFeature(feature);
        return this;
    }

    public void setFeature(String feature) {
        this.feature = feature;
    }

    public Integer getCostUnits() {
        return this.costUnits;
    }

    public UsageEvent costUnits(Integer costUnits) {
        this.setCostUnits(costUnits);
        return this;
    }

    public void setCostUnits(Integer costUnits) {
        this.costUnits = costUnits;
    }

    public Instant getOccurredAt() {
        return this.occurredAt;
    }

    public UsageEvent occurredAt(Instant occurredAt) {
        this.setOccurredAt(occurredAt);
        return this;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UsageEvent)) {
            return false;
        }
        return getId() != null && getId().equals(((UsageEvent) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "UsageEvent{" +
            "id=" + getId() +
            ", feature='" + getFeature() + "'" +
            ", costUnits=" + getCostUnits() +
            ", occurredAt='" + getOccurredAt() + "'" +
            "}";
    }
}
