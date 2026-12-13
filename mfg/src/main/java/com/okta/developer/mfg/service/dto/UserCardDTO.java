package com.okta.developer.mfg.service.dto;

import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.UserCard} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class UserCardDTO implements Serializable {

    private Long id;

    @NotNull
    private String userKey;

    private String label;

    @NotNull
    private CardProductDTO cardProduct;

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

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public CardProductDTO getCardProduct() {
        return cardProduct;
    }

    public void setCardProduct(CardProductDTO cardProduct) {
        this.cardProduct = cardProduct;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UserCardDTO)) {
            return false;
        }

        UserCardDTO userCardDTO = (UserCardDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, userCardDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "UserCardDTO{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", label='" + getLabel() + "'" +
            ", cardProduct=" + getCardProduct() +
            "}";
    }
}
