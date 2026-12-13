package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.util.HashSet;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A CardProduct.
 */
@Table("card_product")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class CardProduct implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("issuer")
    private String issuer;

    @NotNull
    @Column("name")
    private String name;

    @Column("network")
    private String network;

    @Column("type")
    private String type;

    @Column("tier")
    private String tier;

    @Column("image_url")
    private String imageUrl;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "cardProduct" }, allowSetters = true)
    private Set<UserCard> userCardses = new HashSet<>();

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "offer", "cardProduct", "programme" }, allowSetters = true)
    private Set<EligibilityRule> eligibilityRuleses = new HashSet<>();

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public CardProduct id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getIssuer() {
        return this.issuer;
    }

    public CardProduct issuer(String issuer) {
        this.setIssuer(issuer);
        return this;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getName() {
        return this.name;
    }

    public CardProduct name(String name) {
        this.setName(name);
        return this;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNetwork() {
        return this.network;
    }

    public CardProduct network(String network) {
        this.setNetwork(network);
        return this;
    }

    public void setNetwork(String network) {
        this.network = network;
    }

    public String getType() {
        return this.type;
    }

    public CardProduct type(String type) {
        this.setType(type);
        return this;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTier() {
        return this.tier;
    }

    public CardProduct tier(String tier) {
        this.setTier(tier);
        return this;
    }

    public void setTier(String tier) {
        this.tier = tier;
    }

    public String getImageUrl() {
        return this.imageUrl;
    }

    public CardProduct imageUrl(String imageUrl) {
        this.setImageUrl(imageUrl);
        return this;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public Set<UserCard> getUserCardses() {
        return this.userCardses;
    }

    public void setUserCardses(Set<UserCard> userCards) {
        if (this.userCardses != null) {
            this.userCardses.forEach(i -> i.setCardProduct(null));
        }
        if (userCards != null) {
            userCards.forEach(i -> i.setCardProduct(this));
        }
        this.userCardses = userCards;
    }

    public CardProduct userCardses(Set<UserCard> userCards) {
        this.setUserCardses(userCards);
        return this;
    }

    public CardProduct addUserCards(UserCard userCard) {
        this.userCardses.add(userCard);
        userCard.setCardProduct(this);
        return this;
    }

    public CardProduct removeUserCards(UserCard userCard) {
        this.userCardses.remove(userCard);
        userCard.setCardProduct(null);
        return this;
    }

    public Set<EligibilityRule> getEligibilityRuleses() {
        return this.eligibilityRuleses;
    }

    public void setEligibilityRuleses(Set<EligibilityRule> eligibilityRules) {
        if (this.eligibilityRuleses != null) {
            this.eligibilityRuleses.forEach(i -> i.setCardProduct(null));
        }
        if (eligibilityRules != null) {
            eligibilityRules.forEach(i -> i.setCardProduct(this));
        }
        this.eligibilityRuleses = eligibilityRules;
    }

    public CardProduct eligibilityRuleses(Set<EligibilityRule> eligibilityRules) {
        this.setEligibilityRuleses(eligibilityRules);
        return this;
    }

    public CardProduct addEligibilityRules(EligibilityRule eligibilityRule) {
        this.eligibilityRuleses.add(eligibilityRule);
        eligibilityRule.setCardProduct(this);
        return this;
    }

    public CardProduct removeEligibilityRules(EligibilityRule eligibilityRule) {
        this.eligibilityRuleses.remove(eligibilityRule);
        eligibilityRule.setCardProduct(null);
        return this;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CardProduct)) {
            return false;
        }
        return getId() != null && getId().equals(((CardProduct) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "CardProduct{" +
            "id=" + getId() +
            ", issuer='" + getIssuer() + "'" +
            ", name='" + getName() + "'" +
            ", network='" + getNetwork() + "'" +
            ", type='" + getType() + "'" +
            ", tier='" + getTier() + "'" +
            ", imageUrl='" + getImageUrl() + "'" +
            "}";
    }
}
