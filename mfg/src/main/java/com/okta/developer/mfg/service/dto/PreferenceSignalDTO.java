package com.okta.developer.mfg.service.dto;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.PreferenceSignal} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class PreferenceSignalDTO implements Serializable {

    private Long id;

    @NotNull
    private String userKey;

    private OfferCategory category;

    private String attribute;

    private Double weight;

    private Instant updatedAt;

    private MerchantDTO merchant;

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

    public String getAttribute() {
        return attribute;
    }

    public void setAttribute(String attribute) {
        this.attribute = attribute;
    }

    public Double getWeight() {
        return weight;
    }

    public void setWeight(Double weight) {
        this.weight = weight;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public MerchantDTO getMerchant() {
        return merchant;
    }

    public void setMerchant(MerchantDTO merchant) {
        this.merchant = merchant;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PreferenceSignalDTO)) {
            return false;
        }

        PreferenceSignalDTO preferenceSignalDTO = (PreferenceSignalDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, preferenceSignalDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "PreferenceSignalDTO{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", category='" + getCategory() + "'" +
            ", attribute='" + getAttribute() + "'" +
            ", weight=" + getWeight() +
            ", updatedAt='" + getUpdatedAt() + "'" +
            ", merchant=" + getMerchant() +
            "}";
    }
}
