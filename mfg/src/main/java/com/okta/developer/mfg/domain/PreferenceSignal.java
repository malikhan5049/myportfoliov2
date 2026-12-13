package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A PreferenceSignal.
 */
@Table("preference_signal")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class PreferenceSignal implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("user_key")
    private String userKey;

    @Column("category")
    private OfferCategory category;

    @Column("attribute")
    private String attribute;

    @Column("weight")
    private Double weight;

    @Column("updated_at")
    private Instant updatedAt;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "brancheses", "offerses", "preferenceSignalses" }, allowSetters = true)
    private Merchant merchant;

    @Column("merchant_id")
    private Long merchantId;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public PreferenceSignal id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return this.userKey;
    }

    public PreferenceSignal userKey(String userKey) {
        this.setUserKey(userKey);
        return this;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public OfferCategory getCategory() {
        return this.category;
    }

    public PreferenceSignal category(OfferCategory category) {
        this.setCategory(category);
        return this;
    }

    public void setCategory(OfferCategory category) {
        this.category = category;
    }

    public String getAttribute() {
        return this.attribute;
    }

    public PreferenceSignal attribute(String attribute) {
        this.setAttribute(attribute);
        return this;
    }

    public void setAttribute(String attribute) {
        this.attribute = attribute;
    }

    public Double getWeight() {
        return this.weight;
    }

    public PreferenceSignal weight(Double weight) {
        this.setWeight(weight);
        return this;
    }

    public void setWeight(Double weight) {
        this.weight = weight;
    }

    public Instant getUpdatedAt() {
        return this.updatedAt;
    }

    public PreferenceSignal updatedAt(Instant updatedAt) {
        this.setUpdatedAt(updatedAt);
        return this;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Merchant getMerchant() {
        return this.merchant;
    }

    public void setMerchant(Merchant merchant) {
        this.merchant = merchant;
        this.merchantId = merchant != null ? merchant.getId() : null;
    }

    public PreferenceSignal merchant(Merchant merchant) {
        this.setMerchant(merchant);
        return this;
    }

    public Long getMerchantId() {
        return this.merchantId;
    }

    public void setMerchantId(Long merchant) {
        this.merchantId = merchant;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PreferenceSignal)) {
            return false;
        }
        return getId() != null && getId().equals(((PreferenceSignal) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "PreferenceSignal{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", category='" + getCategory() + "'" +
            ", attribute='" + getAttribute() + "'" +
            ", weight=" + getWeight() +
            ", updatedAt='" + getUpdatedAt() + "'" +
            "}";
    }
}
