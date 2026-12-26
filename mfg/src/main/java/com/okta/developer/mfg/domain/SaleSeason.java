package com.okta.developer.mfg.domain;

import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A SaleSeason.
 */
@Table("sale_season")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class SaleSeason implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("key")
    private String key;

    @Column("name_en")
    private String nameEn;

    @Column("name_ar")
    private String nameAr;

    @Column("start_date")
    private LocalDate startDate;

    @Column("end_date")
    private LocalDate endDate;

    @Column("region")
    private String region;

    @Column("confidence")
    private OfferConfidence confidence;

    @Column("source_url")
    private String sourceUrl;

    @Column("last_verified_at")
    private Instant lastVerifiedAt;

    @Column("notes")
    private String notes;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public SaleSeason id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getKey() {
        return this.key;
    }

    public SaleSeason key(String key) {
        this.setKey(key);
        return this;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getNameEn() {
        return this.nameEn;
    }

    public SaleSeason nameEn(String nameEn) {
        this.setNameEn(nameEn);
        return this;
    }

    public void setNameEn(String nameEn) {
        this.nameEn = nameEn;
    }

    public String getNameAr() {
        return this.nameAr;
    }

    public SaleSeason nameAr(String nameAr) {
        this.setNameAr(nameAr);
        return this;
    }

    public void setNameAr(String nameAr) {
        this.nameAr = nameAr;
    }

    public LocalDate getStartDate() {
        return this.startDate;
    }

    public SaleSeason startDate(LocalDate startDate) {
        this.setStartDate(startDate);
        return this;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return this.endDate;
    }

    public SaleSeason endDate(LocalDate endDate) {
        this.setEndDate(endDate);
        return this;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getRegion() {
        return this.region;
    }

    public SaleSeason region(String region) {
        this.setRegion(region);
        return this;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public OfferConfidence getConfidence() {
        return this.confidence;
    }

    public SaleSeason confidence(OfferConfidence confidence) {
        this.setConfidence(confidence);
        return this;
    }

    public void setConfidence(OfferConfidence confidence) {
        this.confidence = confidence;
    }

    public String getSourceUrl() {
        return this.sourceUrl;
    }

    public SaleSeason sourceUrl(String sourceUrl) {
        this.setSourceUrl(sourceUrl);
        return this;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public Instant getLastVerifiedAt() {
        return this.lastVerifiedAt;
    }

    public SaleSeason lastVerifiedAt(Instant lastVerifiedAt) {
        this.setLastVerifiedAt(lastVerifiedAt);
        return this;
    }

    public void setLastVerifiedAt(Instant lastVerifiedAt) {
        this.lastVerifiedAt = lastVerifiedAt;
    }

    public String getNotes() {
        return this.notes;
    }

    public SaleSeason notes(String notes) {
        this.setNotes(notes);
        return this;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SaleSeason)) {
            return false;
        }
        return getId() != null && getId().equals(((SaleSeason) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "SaleSeason{" +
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
