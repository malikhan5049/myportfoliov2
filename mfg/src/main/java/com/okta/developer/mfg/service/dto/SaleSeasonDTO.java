package com.okta.developer.mfg.service.dto;

import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.SaleSeason} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class SaleSeasonDTO implements Serializable {

    private Long id;

    @NotNull
    private String key;

    private String nameEn;

    private String nameAr;

    private LocalDate startDate;

    private LocalDate endDate;

    private String region;

    private OfferConfidence confidence;

    private String sourceUrl;

    private Instant lastVerifiedAt;

    private String notes;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getNameEn() {
        return nameEn;
    }

    public void setNameEn(String nameEn) {
        this.nameEn = nameEn;
    }

    public String getNameAr() {
        return nameAr;
    }

    public void setNameAr(String nameAr) {
        this.nameAr = nameAr;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public OfferConfidence getConfidence() {
        return confidence;
    }

    public void setConfidence(OfferConfidence confidence) {
        this.confidence = confidence;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public Instant getLastVerifiedAt() {
        return lastVerifiedAt;
    }

    public void setLastVerifiedAt(Instant lastVerifiedAt) {
        this.lastVerifiedAt = lastVerifiedAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SaleSeasonDTO)) {
            return false;
        }

        SaleSeasonDTO saleSeasonDTO = (SaleSeasonDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, saleSeasonDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "SaleSeasonDTO{" +
            "id=" + getId() +
            ", key='" + getKey() + "'" +
            ", nameEn='" + getNameEn() + "'" +
            ", nameAr='" + getNameAr() + "'" +
            ", startDate='" + getStartDate() + "'" +
            ", endDate='" + getEndDate() + "'" +
            ", region='" + getRegion() + "'" +
            ", confidence='" + getConfidence() + "'" +
            ", sourceUrl='" + getSourceUrl() + "'" +
            ", lastVerifiedAt='" + getLastVerifiedAt() + "'" +
            ", notes='" + getNotes() + "'" +
            "}";
    }
}
