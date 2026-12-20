package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A EligibilityRule.
 */
@Table("eligibility_rule")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class EligibilityRule implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("kind")
    private EligibilityKind kind;

    @Column("text_en")
    private String textEn;

    @Column("text_ar")
    private String textAr;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(
        value = { "merchant", "branch", "windowses", "eligibilityRuleses", "commitmentItemses", "savingsEventses" },
        allowSetters = true
    )
    private Offer offer;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "userCardses", "eligibilityRuleses" }, allowSetters = true)
    private CardProduct cardProduct;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "eligibilityRuleses" }, allowSetters = true)
    private MembershipProgramme programme;

    @Column("offer_id")
    private Long offerId;

    @Column("card_product_id")
    private Long cardProductId;

    @Column("programme_id")
    private Long programmeId;

    @Column("card_issuer")
    private String cardIssuer;

    @Column("card_network")
    private String cardNetwork;

    @Column("card_type")
    private String cardType;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public EligibilityRule id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public EligibilityKind getKind() {
        return this.kind;
    }

    public EligibilityRule kind(EligibilityKind kind) {
        this.setKind(kind);
        return this;
    }

    public void setKind(EligibilityKind kind) {
        this.kind = kind;
    }

    public String getTextEn() {
        return this.textEn;
    }

    public EligibilityRule textEn(String textEn) {
        this.setTextEn(textEn);
        return this;
    }

    public void setTextEn(String textEn) {
        this.textEn = textEn;
    }

    public String getTextAr() {
        return this.textAr;
    }

    public EligibilityRule textAr(String textAr) {
        this.setTextAr(textAr);
        return this;
    }

    public void setTextAr(String textAr) {
        this.textAr = textAr;
    }

    public Offer getOffer() {
        return this.offer;
    }

    public void setOffer(Offer offer) {
        this.offer = offer;
        this.offerId = offer != null ? offer.getId() : null;
    }

    public EligibilityRule offer(Offer offer) {
        this.setOffer(offer);
        return this;
    }

    public CardProduct getCardProduct() {
        return this.cardProduct;
    }

    public void setCardProduct(CardProduct cardProduct) {
        this.cardProduct = cardProduct;
        this.cardProductId = cardProduct != null ? cardProduct.getId() : null;
    }

    public EligibilityRule cardProduct(CardProduct cardProduct) {
        this.setCardProduct(cardProduct);
        return this;
    }

    public MembershipProgramme getProgramme() {
        return this.programme;
    }

    public void setProgramme(MembershipProgramme membershipProgramme) {
        this.programme = membershipProgramme;
        this.programmeId = membershipProgramme != null ? membershipProgramme.getId() : null;
    }

    public EligibilityRule programme(MembershipProgramme membershipProgramme) {
        this.setProgramme(membershipProgramme);
        return this;
    }

    public Long getOfferId() {
        return this.offerId;
    }

    public void setOfferId(Long offer) {
        this.offerId = offer;
    }

    public Long getCardProductId() {
        return this.cardProductId;
    }

    public void setCardProductId(Long cardProduct) {
        this.cardProductId = cardProduct;
    }

    public Long getProgrammeId() {
        return this.programmeId;
    }

    public void setProgrammeId(Long membershipProgramme) {
        this.programmeId = membershipProgramme;
    }

    public String getCardIssuer() {
        return this.cardIssuer;
    }

    public EligibilityRule cardIssuer(String cardIssuer) {
        this.setCardIssuer(cardIssuer);
        return this;
    }

    public void setCardIssuer(String cardIssuer) {
        this.cardIssuer = cardIssuer;
    }

    public String getCardNetwork() {
        return this.cardNetwork;
    }

    public EligibilityRule cardNetwork(String cardNetwork) {
        this.setCardNetwork(cardNetwork);
        return this;
    }

    public void setCardNetwork(String cardNetwork) {
        this.cardNetwork = cardNetwork;
    }

    public String getCardType() {
        return this.cardType;
    }

    public EligibilityRule cardType(String cardType) {
        this.setCardType(cardType);
        return this;
    }

    public void setCardType(String cardType) {
        this.cardType = cardType;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EligibilityRule)) {
            return false;
        }
        return getId() != null && getId().equals(((EligibilityRule) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "EligibilityRule{" +
            "id=" + getId() +
            ", kind='" + getKind() + "'" +
            ", textEn='" + getTextEn() + "'" +
            ", textAr='" + getTextAr() + "'" +
            "}";
    }
}
