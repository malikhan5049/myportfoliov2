package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A Merchant.
 */
@Table("merchant")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class Merchant implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("name_en")
    private String nameEn;

    @Column("name_ar")
    private String nameAr;

    @NotNull
    @Column("slug")
    private String slug;

    @NotNull
    @Column("category")
    private OfferCategory category;

    @Column("logo")
    private String logo;

    @Column("website")
    private String website;

    @Column("phone")
    private String phone;

    @Column("app_url")
    private String appUrl;

    @Column("brand_key")
    private String brandKey;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "merchant", "offerses" }, allowSetters = true)
    private Set<Branch> brancheses = new HashSet<>();

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(
        value = { "merchant", "branch", "windowses", "eligibilityRuleses", "commitmentItemses", "savingsEventses" },
        allowSetters = true
    )
    private Set<Offer> offerses = new HashSet<>();

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "merchant" }, allowSetters = true)
    private Set<PreferenceSignal> preferenceSignalses = new HashSet<>();

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public Merchant id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNameEn() {
        return this.nameEn;
    }

    public Merchant nameEn(String nameEn) {
        this.setNameEn(nameEn);
        return this;
    }

    public void setNameEn(String nameEn) {
        this.nameEn = nameEn;
    }

    public String getNameAr() {
        return this.nameAr;
    }

    public Merchant nameAr(String nameAr) {
        this.setNameAr(nameAr);
        return this;
    }

    public void setNameAr(String nameAr) {
        this.nameAr = nameAr;
    }

    public String getSlug() {
        return this.slug;
    }

    public Merchant slug(String slug) {
        this.setSlug(slug);
        return this;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public OfferCategory getCategory() {
        return this.category;
    }

    public Merchant category(OfferCategory category) {
        this.setCategory(category);
        return this;
    }

    public void setCategory(OfferCategory category) {
        this.category = category;
    }

    public String getLogo() {
        return this.logo;
    }

    public Merchant logo(String logo) {
        this.setLogo(logo);
        return this;
    }

    public void setLogo(String logo) {
        this.logo = logo;
    }

    public String getWebsite() {
        return this.website;
    }

    public Merchant website(String website) {
        this.setWebsite(website);
        return this;
    }

    public void setWebsite(String website) {
        this.website = website;
    }

    public String getPhone() {
        return this.phone;
    }

    public Merchant phone(String phone) {
        this.setPhone(phone);
        return this;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAppUrl() {
        return this.appUrl;
    }

    public Merchant appUrl(String appUrl) {
        this.setAppUrl(appUrl);
        return this;
    }

    public void setAppUrl(String appUrl) {
        this.appUrl = appUrl;
    }

    public String getBrandKey() {
        return this.brandKey;
    }

    public Merchant brandKey(String brandKey) {
        this.setBrandKey(brandKey);
        return this;
    }

    public void setBrandKey(String brandKey) {
        this.brandKey = brandKey;
    }

    public Set<Branch> getBrancheses() {
        return this.brancheses;
    }

    public void setBrancheses(Set<Branch> branches) {
        if (this.brancheses != null) {
            this.brancheses.forEach(i -> i.setMerchant(null));
        }
        if (branches != null) {
            branches.forEach(i -> i.setMerchant(this));
        }
        this.brancheses = branches;
    }

    public Merchant brancheses(Set<Branch> branches) {
        this.setBrancheses(branches);
        return this;
    }

    public Merchant addBranches(Branch branch) {
        this.brancheses.add(branch);
        branch.setMerchant(this);
        return this;
    }

    public Merchant removeBranches(Branch branch) {
        this.brancheses.remove(branch);
        branch.setMerchant(null);
        return this;
    }

    public Set<Offer> getOfferses() {
        return this.offerses;
    }

    public void setOfferses(Set<Offer> offers) {
        if (this.offerses != null) {
            this.offerses.forEach(i -> i.setMerchant(null));
        }
        if (offers != null) {
            offers.forEach(i -> i.setMerchant(this));
        }
        this.offerses = offers;
    }

    public Merchant offerses(Set<Offer> offers) {
        this.setOfferses(offers);
        return this;
    }

    public Merchant addOffers(Offer offer) {
        this.offerses.add(offer);
        offer.setMerchant(this);
        return this;
    }

    public Merchant removeOffers(Offer offer) {
        this.offerses.remove(offer);
        offer.setMerchant(null);
        return this;
    }

    public Set<PreferenceSignal> getPreferenceSignalses() {
        return this.preferenceSignalses;
    }

    public void setPreferenceSignalses(Set<PreferenceSignal> preferenceSignals) {
        if (this.preferenceSignalses != null) {
            this.preferenceSignalses.forEach(i -> i.setMerchant(null));
        }
        if (preferenceSignals != null) {
            preferenceSignals.forEach(i -> i.setMerchant(this));
        }
        this.preferenceSignalses = preferenceSignals;
    }

    public Merchant preferenceSignalses(Set<PreferenceSignal> preferenceSignals) {
        this.setPreferenceSignalses(preferenceSignals);
        return this;
    }

    public Merchant addPreferenceSignals(PreferenceSignal preferenceSignal) {
        this.preferenceSignalses.add(preferenceSignal);
        preferenceSignal.setMerchant(this);
        return this;
    }

    public Merchant removePreferenceSignals(PreferenceSignal preferenceSignal) {
        this.preferenceSignalses.remove(preferenceSignal);
        preferenceSignal.setMerchant(null);
        return this;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Merchant)) {
            return false;
        }
        return getId() != null && getId().equals(((Merchant) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "Merchant{" +
            "id=" + getId() +
            ", nameEn='" + getNameEn() + "'" +
            ", nameAr='" + getNameAr() + "'" +
            ", slug='" + getSlug() + "'" +
            ", category='" + getCategory() + "'" +
            ", logo='" + getLogo() + "'" +
            ", website='" + getWebsite() + "'" +
            ", phone='" + getPhone() + "'" +
            ", appUrl='" + getAppUrl() + "'" +
            ", brandKey='" + getBrandKey() + "'" +
            "}";
    }
}
