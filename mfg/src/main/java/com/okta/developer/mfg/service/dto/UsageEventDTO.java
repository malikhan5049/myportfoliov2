package com.okta.developer.mfg.service.dto;

import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.UsageEvent} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class UsageEventDTO implements Serializable {

    private Long id;

    @NotNull
    private String feature;

    @NotNull
    private Integer costUnits;

    @NotNull
    private Instant occurredAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFeature() {
        return feature;
    }

    public void setFeature(String feature) {
        this.feature = feature;
    }

    public Integer getCostUnits() {
        return costUnits;
    }

    public void setCostUnits(Integer costUnits) {
        this.costUnits = costUnits;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UsageEventDTO)) {
            return false;
        }

        UsageEventDTO usageEventDTO = (UsageEventDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, usageEventDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "UsageEventDTO{" +
            "id=" + getId() +
            ", feature='" + getFeature() + "'" +
            ", costUnits=" + getCostUnits() +
            ", occurredAt='" + getOccurredAt() + "'" +
            "}";
    }
}
