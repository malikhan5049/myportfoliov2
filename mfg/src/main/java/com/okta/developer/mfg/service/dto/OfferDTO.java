package com.okta.developer.mfg.service.dto;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.Offer} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class OfferDTO implements Serializable {

    private Long id;

    @NotNull
    private String offerKey;

    @NotNull
    private String titleEn;

    private String titleAr;

    private String summaryEn;

    private String summaryAr;

    @NotNull
    private OfferChannel channel;

    @NotNull
    private OfferCategory category;

    private OfferCondition condition;

    private BigDecimal price;

    private BigDecimal originalPrice;

    private String currency;

    private String externalId;

    @NotNull
    private OfferStatus status;

    @NotNull
    private SourceTier sourceTier;

    private DatasetTier datasetTier;

    @NotNull
    private String sourceUrl;

    @NotNull
    private Instant lastVerifiedAt;

    private OfferConfidence confidence;

    private String deepLink;

    private String flyerUrl;

    private Integer flyerPages;

    private Instant expiredAt;

    private Instant withdrawnAt;

    private Instant lastSeenAt;

    @NotNull
    private MerchantDTO merchant;

    private BranchDTO branch;

    private String affiliateMerchant;

    private String affiliateProgram;

    private String affiliateDestinationUrl;

    private String affiliateCouponCode;

    private String affiliateCommissionType;

    private BigDecimal affiliateCommissionRate;

    private Integer affiliateCookieWindowDays;

    private Boolean affiliateDisclosure;

    private Instant affiliateLastVerifiedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOfferKey() {
        return offerKey;
    }

    public void setOfferKey(String offerKey) {
        this.offerKey = offerKey;
    }

    public String getTitleEn() {
        return titleEn;
    }

    public void setTitleEn(String titleEn) {
        this.titleEn = titleEn;
    }

    public String getTitleAr() {
        return titleAr;
    }

    public void setTitleAr(String titleAr) {
        this.titleAr = titleAr;
    }

    public String getSummaryEn() {
        return summaryEn;
    }

    public void setSummaryEn(String summaryEn) {
        this.summaryEn = summaryEn;
    }

    public String getSummaryAr() {
        return summaryAr;
    }

    public void setSummaryAr(String summaryAr) {
        this.summaryAr = summaryAr;
    }

    public OfferChannel getChannel() {
        return channel;
    }

    public void setChannel(OfferChannel channel) {
        this.channel = channel;
    }

    public OfferCategory getCategory() {
        return category;
    }

    public void setCategory(OfferCategory category) {
        this.category = category;
    }

    public OfferCondition getCondition() {
        return condition;
    }

    public void setCondition(OfferCondition condition) {
        this.condition = condition;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public BigDecimal getOriginalPrice() {
        return originalPrice;
    }

    public void setOriginalPrice(BigDecimal originalPrice) {
        this.originalPrice = originalPrice;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getExternalId() {
        return externalId;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public OfferStatus getStatus() {
        return status;
    }

    public void setStatus(OfferStatus status) {
        this.status = status;
    }

    public SourceTier getSourceTier() {
        return sourceTier;
    }

    public void setSourceTier(SourceTier sourceTier) {
        this.sourceTier = sourceTier;
    }

    public DatasetTier getDatasetTier() {
        return datasetTier;
    }

    public void setDatasetTier(DatasetTier datasetTier) {
        this.datasetTier = datasetTier;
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

    public OfferConfidence getConfidence() {
        return confidence;
    }

    public void setConfidence(OfferConfidence confidence) {
        this.confidence = confidence;
    }

    public String getDeepLink() {
        return deepLink;
    }

    public void setDeepLink(String deepLink) {
        this.deepLink = deepLink;
    }

    public String getFlyerUrl() {
        return flyerUrl;
    }

    public void setFlyerUrl(String flyerUrl) {
        this.flyerUrl = flyerUrl;
    }

    public Integer getFlyerPages() {
        return flyerPages;
    }

    public void setFlyerPages(Integer flyerPages) {
        this.flyerPages = flyerPages;
    }

    public Instant getExpiredAt() {
        return expiredAt;
    }

    public void setExpiredAt(Instant expiredAt) {
        this.expiredAt = expiredAt;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public void setWithdrawnAt(Instant withdrawnAt) {
        this.withdrawnAt = withdrawnAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public MerchantDTO getMerchant() {
        return merchant;
    }

    public void setMerchant(MerchantDTO merchant) {
        this.merchant = merchant;
    }

    public BranchDTO getBranch() {
        return branch;
    }

    public void setBranch(BranchDTO branch) {
        this.branch = branch;
    }

    public String getAffiliateMerchant() {
        return affiliateMerchant;
    }

    public void setAffiliateMerchant(String affiliateMerchant) {
        this.affiliateMerchant = affiliateMerchant;
    }

    public String getAffiliateProgram() {
        return affiliateProgram;
    }

    public void setAffiliateProgram(String affiliateProgram) {
        this.affiliateProgram = affiliateProgram;
    }

    public String getAffiliateDestinationUrl() {
        return affiliateDestinationUrl;
    }

    public void setAffiliateDestinationUrl(String affiliateDestinationUrl) {
        this.affiliateDestinationUrl = affiliateDestinationUrl;
    }

    public String getAffiliateCouponCode() {
        return affiliateCouponCode;
    }

    public void setAffiliateCouponCode(String affiliateCouponCode) {
        this.affiliateCouponCode = affiliateCouponCode;
    }

    public String getAffiliateCommissionType() {
        return affiliateCommissionType;
    }

    public void setAffiliateCommissionType(String affiliateCommissionType) {
        this.affiliateCommissionType = affiliateCommissionType;
    }

    public BigDecimal getAffiliateCommissionRate() {
        return affiliateCommissionRate;
    }

    public void setAffiliateCommissionRate(BigDecimal affiliateCommissionRate) {
        this.affiliateCommissionRate = affiliateCommissionRate;
    }

    public Integer getAffiliateCookieWindowDays() {
        return affiliateCookieWindowDays;
    }

    public void setAffiliateCookieWindowDays(Integer affiliateCookieWindowDays) {
        this.affiliateCookieWindowDays = affiliateCookieWindowDays;
    }

    public Boolean getAffiliateDisclosure() {
        return affiliateDisclosure;
    }

    public void setAffiliateDisclosure(Boolean affiliateDisclosure) {
        this.affiliateDisclosure = affiliateDisclosure;
    }

    public Instant getAffiliateLastVerifiedAt() {
        return affiliateLastVerifiedAt;
    }

    public void setAffiliateLastVerifiedAt(Instant affiliateLastVerifiedAt) {
        this.affiliateLastVerifiedAt = affiliateLastVerifiedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof OfferDTO)) {
            return false;
        }

        OfferDTO offerDTO = (OfferDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, offerDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "OfferDTO{" +
            "id=" + getId() +
            ", offerKey='" + getOfferKey() + "'" +
            ", titleEn='" + getTitleEn() + "'" +
            ", titleAr='" + getTitleAr() + "'" +
            ", summaryEn='" + getSummaryEn() + "'" +
            ", summaryAr='" + getSummaryAr() + "'" +
            ", channel='" + getChannel() + "'" +
            ", category='" + getCategory() + "'" +
            ", condition='" + getCondition() + "'" +
            ", price=" + getPrice() +
            ", originalPrice=" + getOriginalPrice() +
            ", currency='" + getCurrency() + "'" +
            ", externalId='" + getExternalId() + "'" +
            ", status='" + getStatus() + "'" +
            ", sourceTier='" + getSourceTier() + "'" +
            ", datasetTier='" + getDatasetTier() + "'" +
            ", sourceUrl='" + getSourceUrl() + "'" +
            ", lastVerifiedAt='" + getLastVerifiedAt() + "'" +
            ", confidence='" + getConfidence() + "'" +
            ", deepLink='" + getDeepLink() + "'" +
            ", flyerUrl='" + getFlyerUrl() + "'" +
            ", flyerPages=" + getFlyerPages() +
            ", expiredAt='" + getExpiredAt() + "'" +
            ", withdrawnAt='" + getWithdrawnAt() + "'" +
            ", lastSeenAt='" + getLastSeenAt() + "'" +
            ", merchant=" + getMerchant() +
            ", branch=" + getBranch() +
            "}";
    }
}
