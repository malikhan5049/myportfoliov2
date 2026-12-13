package com.okta.developer.mfg.service.dto;

import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.MembershipProgramme} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class MembershipProgrammeDTO implements Serializable {

    private Long id;

    @NotNull
    private String name;

    private BigDecimal price;

    private String renewalPeriod;

    private String affiliateUrl;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getRenewalPeriod() {
        return renewalPeriod;
    }

    public void setRenewalPeriod(String renewalPeriod) {
        this.renewalPeriod = renewalPeriod;
    }

    public String getAffiliateUrl() {
        return affiliateUrl;
    }

    public void setAffiliateUrl(String affiliateUrl) {
        this.affiliateUrl = affiliateUrl;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof MembershipProgrammeDTO)) {
            return false;
        }

        MembershipProgrammeDTO membershipProgrammeDTO = (MembershipProgrammeDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, membershipProgrammeDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "MembershipProgrammeDTO{" +
            "id=" + getId() +
            ", name='" + getName() + "'" +
            ", price=" + getPrice() +
            ", renewalPeriod='" + getRenewalPeriod() + "'" +
            ", affiliateUrl='" + getAffiliateUrl() + "'" +
            "}";
    }
}
