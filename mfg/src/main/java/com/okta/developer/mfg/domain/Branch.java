package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A Branch.
 */
@Table("branch")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class Branch implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @Column("address_en")
    private String addressEn;

    @Column("address_ar")
    private String addressAr;

    @NotNull
    @Column("city")
    private String city;

    @NotNull
    @Column("latitude")
    private Double latitude;

    @NotNull
    @Column("longitude")
    private Double longitude;

    @Column("place_id")
    private String placeId;

    @Column("hours")
    private String hours;

    @Column("verified_at")
    private Instant verifiedAt;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "brancheses", "offerses", "preferenceSignalses" }, allowSetters = true)
    private Merchant merchant;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(
        value = { "merchant", "branch", "windowses", "eligibilityRuleses", "commitmentItemses", "savingsEventses" },
        allowSetters = true
    )
    private Set<Offer> offerses = new HashSet<>();

    @Column("merchant_id")
    private Long merchantId;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public Branch id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getAddressEn() {
        return this.addressEn;
    }

    public Branch addressEn(String addressEn) {
        this.setAddressEn(addressEn);
        return this;
    }

    public void setAddressEn(String addressEn) {
        this.addressEn = addressEn;
    }

    public String getAddressAr() {
        return this.addressAr;
    }

    public Branch addressAr(String addressAr) {
        this.setAddressAr(addressAr);
        return this;
    }

    public void setAddressAr(String addressAr) {
        this.addressAr = addressAr;
    }

    public String getCity() {
        return this.city;
    }

    public Branch city(String city) {
        this.setCity(city);
        return this;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public Double getLatitude() {
        return this.latitude;
    }

    public Branch latitude(Double latitude) {
        this.setLatitude(latitude);
        return this;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return this.longitude;
    }

    public Branch longitude(Double longitude) {
        this.setLongitude(longitude);
        return this;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public String getPlaceId() {
        return this.placeId;
    }

    public Branch placeId(String placeId) {
        this.setPlaceId(placeId);
        return this;
    }

    public void setPlaceId(String placeId) {
        this.placeId = placeId;
    }

    public String getHours() {
        return this.hours;
    }

    public Branch hours(String hours) {
        this.setHours(hours);
        return this;
    }

    public void setHours(String hours) {
        this.hours = hours;
    }

    public Instant getVerifiedAt() {
        return this.verifiedAt;
    }

    public Branch verifiedAt(Instant verifiedAt) {
        this.setVerifiedAt(verifiedAt);
        return this;
    }

    public void setVerifiedAt(Instant verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public Merchant getMerchant() {
        return this.merchant;
    }

    public void setMerchant(Merchant merchant) {
        this.merchant = merchant;
        this.merchantId = merchant != null ? merchant.getId() : null;
    }

    public Branch merchant(Merchant merchant) {
        this.setMerchant(merchant);
        return this;
    }

    public Set<Offer> getOfferses() {
        return this.offerses;
    }

    public void setOfferses(Set<Offer> offers) {
        if (this.offerses != null) {
            this.offerses.forEach(i -> i.setBranch(null));
        }
        if (offers != null) {
            offers.forEach(i -> i.setBranch(this));
        }
        this.offerses = offers;
    }

    public Branch offerses(Set<Offer> offers) {
        this.setOfferses(offers);
        return this;
    }

    public Branch addOffers(Offer offer) {
        this.offerses.add(offer);
        offer.setBranch(this);
        return this;
    }

    public Branch removeOffers(Offer offer) {
        this.offerses.remove(offer);
        offer.setBranch(null);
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
        if (!(o instanceof Branch)) {
            return false;
        }
        return getId() != null && getId().equals(((Branch) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "Branch{" +
            "id=" + getId() +
            ", addressEn='" + getAddressEn() + "'" +
            ", addressAr='" + getAddressAr() + "'" +
            ", city='" + getCity() + "'" +
            ", latitude=" + getLatitude() +
            ", longitude=" + getLongitude() +
            ", placeId='" + getPlaceId() + "'" +
            ", hours='" + getHours() + "'" +
            ", verifiedAt='" + getVerifiedAt() + "'" +
            "}";
    }
}
