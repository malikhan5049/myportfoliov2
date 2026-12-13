package com.okta.developer.mfg.service.dto;

import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.CardProduct} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class CardProductDTO implements Serializable {

    private Long id;

    @NotNull
    private String issuer;

    @NotNull
    private String name;

    private String network;

    private String type;

    private String tier;

    private String imageUrl;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNetwork() {
        return network;
    }

    public void setNetwork(String network) {
        this.network = network;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTier() {
        return tier;
    }

    public void setTier(String tier) {
        this.tier = tier;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CardProductDTO)) {
            return false;
        }

        CardProductDTO cardProductDTO = (CardProductDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, cardProductDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "CardProductDTO{" +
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
