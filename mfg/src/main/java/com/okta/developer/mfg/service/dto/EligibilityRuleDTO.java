package com.okta.developer.mfg.service.dto;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.EligibilityRule} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class EligibilityRuleDTO implements Serializable {

    private Long id;

    @NotNull
    private EligibilityKind kind;

    private String textEn;

    private String textAr;

    @NotNull
    private OfferDTO offer;

    private CardProductDTO cardProduct;

    private MembershipProgrammeDTO programme;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public EligibilityKind getKind() {
        return kind;
    }

    public void setKind(EligibilityKind kind) {
        this.kind = kind;
    }

    public String getTextEn() {
        return textEn;
    }

    public void setTextEn(String textEn) {
        this.textEn = textEn;
    }

    public String getTextAr() {
        return textAr;
    }

    public void setTextAr(String textAr) {
        this.textAr = textAr;
    }

    public OfferDTO getOffer() {
        return offer;
    }

    public void setOffer(OfferDTO offer) {
        this.offer = offer;
    }

    public CardProductDTO getCardProduct() {
        return cardProduct;
    }

    public void setCardProduct(CardProductDTO cardProduct) {
        this.cardProduct = cardProduct;
    }

    public MembershipProgrammeDTO getProgramme() {
        return programme;
    }

    public void setProgramme(MembershipProgrammeDTO programme) {
        this.programme = programme;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EligibilityRuleDTO)) {
            return false;
        }

        EligibilityRuleDTO eligibilityRuleDTO = (EligibilityRuleDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, eligibilityRuleDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "EligibilityRuleDTO{" +
            "id=" + getId() +
            ", kind='" + getKind() + "'" +
            ", textEn='" + getTextEn() + "'" +
            ", textAr='" + getTextAr() + "'" +
            ", offer=" + getOffer() +
            ", cardProduct=" + getCardProduct() +
            ", programme=" + getProgramme() +
            "}";
    }
}
