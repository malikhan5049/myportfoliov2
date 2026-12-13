package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A UserCard.
 */
@Table("user_card")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class UserCard implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("user_key")
    private String userKey;

    @Column("label")
    private String label;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "userCardses", "eligibilityRuleses" }, allowSetters = true)
    private CardProduct cardProduct;

    @Column("card_product_id")
    private Long cardProductId;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public UserCard id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return this.userKey;
    }

    public UserCard userKey(String userKey) {
        this.setUserKey(userKey);
        return this;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public String getLabel() {
        return this.label;
    }

    public UserCard label(String label) {
        this.setLabel(label);
        return this;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public CardProduct getCardProduct() {
        return this.cardProduct;
    }

    public void setCardProduct(CardProduct cardProduct) {
        this.cardProduct = cardProduct;
        this.cardProductId = cardProduct != null ? cardProduct.getId() : null;
    }

    public UserCard cardProduct(CardProduct cardProduct) {
        this.setCardProduct(cardProduct);
        return this;
    }

    public Long getCardProductId() {
        return this.cardProductId;
    }

    public void setCardProductId(Long cardProduct) {
        this.cardProductId = cardProduct;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UserCard)) {
            return false;
        }
        return getId() != null && getId().equals(((UserCard) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "UserCard{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", label='" + getLabel() + "'" +
            "}";
    }
}
