package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A MembershipProgramme.
 */
@Table("membership_programme")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class MembershipProgramme implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("name")
    private String name;

    @Column("price")
    private BigDecimal price;

    @Column("renewal_period")
    private String renewalPeriod;

    @Column("affiliate_url")
    private String affiliateUrl;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "offer", "cardProduct", "programme" }, allowSetters = true)
    private Set<EligibilityRule> eligibilityRuleses = new HashSet<>();

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public MembershipProgramme id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return this.name;
    }

    public MembershipProgramme name(String name) {
        this.setName(name);
        return this;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getPrice() {
        return this.price;
    }

    public MembershipProgramme price(BigDecimal price) {
        this.setPrice(price);
        return this;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getRenewalPeriod() {
        return this.renewalPeriod;
    }

    public MembershipProgramme renewalPeriod(String renewalPeriod) {
        this.setRenewalPeriod(renewalPeriod);
        return this;
    }

    public void setRenewalPeriod(String renewalPeriod) {
        this.renewalPeriod = renewalPeriod;
    }

    public String getAffiliateUrl() {
        return this.affiliateUrl;
    }

    public MembershipProgramme affiliateUrl(String affiliateUrl) {
        this.setAffiliateUrl(affiliateUrl);
        return this;
    }

    public void setAffiliateUrl(String affiliateUrl) {
        this.affiliateUrl = affiliateUrl;
    }

    public Set<EligibilityRule> getEligibilityRuleses() {
        return this.eligibilityRuleses;
    }

    public void setEligibilityRuleses(Set<EligibilityRule> eligibilityRules) {
        if (this.eligibilityRuleses != null) {
            this.eligibilityRuleses.forEach(i -> i.setProgramme(null));
        }
        if (eligibilityRules != null) {
            eligibilityRules.forEach(i -> i.setProgramme(this));
        }
        this.eligibilityRuleses = eligibilityRules;
    }

    public MembershipProgramme eligibilityRuleses(Set<EligibilityRule> eligibilityRules) {
        this.setEligibilityRuleses(eligibilityRules);
        return this;
    }

    public MembershipProgramme addEligibilityRules(EligibilityRule eligibilityRule) {
        this.eligibilityRuleses.add(eligibilityRule);
        eligibilityRule.setProgramme(this);
        return this;
    }

    public MembershipProgramme removeEligibilityRules(EligibilityRule eligibilityRule) {
        this.eligibilityRuleses.remove(eligibilityRule);
        eligibilityRule.setProgramme(null);
        return this;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof MembershipProgramme)) {
            return false;
        }
        return getId() != null && getId().equals(((MembershipProgramme) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "MembershipProgramme{" +
            "id=" + getId() +
            ", name='" + getName() + "'" +
            ", price=" + getPrice() +
            ", renewalPeriod='" + getRenewalPeriod() + "'" +
            ", affiliateUrl='" + getAffiliateUrl() + "'" +
            "}";
    }
}
