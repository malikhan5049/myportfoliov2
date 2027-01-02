package com.okta.developer.mfg.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.OfferBenefitType;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A Offer.
 */
@Table("offer")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class Offer implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("offer_key")
    private String offerKey;

    @NotNull
    @Column("title_en")
    private String titleEn;

    @Column("title_ar")
    private String titleAr;

    @Column("summary_en")
    private String summaryEn;

    @Column("summary_ar")
    private String summaryAr;

    @NotNull
    @Column("channel")
    private OfferChannel channel;

    @NotNull
    @Column("category")
    private OfferCategory category;

    @Column("condition")
    private OfferCondition condition;

    @Column("price")
    private BigDecimal price;

    @Column("original_price")
    private BigDecimal originalPrice;

    @Column("currency")
    private String currency;

    @Column("external_id")
    private String externalId;

    @NotNull
    @Column("status")
    private OfferStatus status;

    @NotNull
    @Column("source_tier")
    private SourceTier sourceTier;

    @NotNull
    @Column("dataset_tier")
    private DatasetTier datasetTier = DatasetTier.BACKGROUND;

    @NotNull
    @Column("source_url")
    private String sourceUrl;

    @NotNull
    @Column("last_verified_at")
    private Instant lastVerifiedAt;

    @Column("confidence")
    private OfferConfidence confidence;

    @Column("deep_link")
    private String deepLink;

    @Column("flyer_url")
    private String flyerUrl;

    @Column("flyer_pages")
    private Integer flyerPages;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "brancheses", "offerses", "preferenceSignalses" }, allowSetters = true)
    private Merchant merchant;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "merchant", "offerses" }, allowSetters = true)
    private Branch branch;

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "offer" }, allowSetters = true)
    private Set<OfferWindow> windowses = new HashSet<>();

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "offer", "cardProduct", "programme" }, allowSetters = true)
    private Set<EligibilityRule> eligibilityRuleses = new HashSet<>();

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "commitment", "offer", "savingsEventses" }, allowSetters = true)
    private Set<CommitmentItem> commitmentItemses = new HashSet<>();

    @org.springframework.data.annotation.Transient
    @JsonIgnoreProperties(value = { "commitmentItem", "offer" }, allowSetters = true)
    private Set<SavingsEvent> savingsEventses = new HashSet<>();

    @Column("merchant_id")
    private Long merchantId;

    @Column("branch_id")
    private Long branchId;

    @Column("expired_at")
    private Instant expiredAt;

    @Column("withdrawn_at")
    private Instant withdrawnAt;

    @Column("last_seen_at")
    private Instant lastSeenAt;

    @NotNull
    @Column("source_id")
    private String sourceId = "LEGACY_MANUAL";

    @Column("source_name")
    private String sourceName;

    @Column("source_license")
    private String sourceLicense;

    @Column("source_attribution_url")
    private String sourceAttributionUrl;

    @NotNull
    @Column("source_priority")
    private Integer sourcePriority = 100;

    @Column("country_code")
    private String countryCode;

    @NotNull
    @Column("market_scope")
    private String marketScope = "GLOBAL";

    @Column("city_key")
    private String cityKey;

    @Column("promo_code")
    private String promoCode;

    @Column("benefit_type")
    private OfferBenefitType benefitType;

    @Column("benefit_value")
    private BigDecimal benefitValue;

    @Column("dedupe_key")
    private String dedupeKey;

    @Column("last_observed_at")
    private Instant lastObservedAt;

    @Column("dedupe_key_v2")
    private String dedupeKeyV2;

    @Column("affiliate_merchant")
    private String affiliateMerchant;

    @Column("affiliate_program")
    private String affiliateProgram;

    @Column("affiliate_destination_url")
    private String affiliateDestinationUrl;

    @Column("affiliate_coupon_code")
    private String affiliateCouponCode;

    @Column("affiliate_commission_type")
    private String affiliateCommissionType;

    @Column("affiliate_commission_rate")
    private BigDecimal affiliateCommissionRate;

    @Column("affiliate_cookie_window_days")
    private Integer affiliateCookieWindowDays;

    @Column("affiliate_disclosure")
    private Boolean affiliateDisclosure = false;

    @Column("affiliate_last_verified_at")
    private Instant affiliateLastVerifiedAt;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public Offer id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOfferKey() {
        return this.offerKey;
    }

    public Offer offerKey(String offerKey) {
        this.setOfferKey(offerKey);
        return this;
    }

    public void setOfferKey(String offerKey) {
        this.offerKey = offerKey;
    }

    public String getTitleEn() {
        return this.titleEn;
    }

    public Offer titleEn(String titleEn) {
        this.setTitleEn(titleEn);
        return this;
    }

    public void setTitleEn(String titleEn) {
        this.titleEn = titleEn;
    }

    public String getTitleAr() {
        return this.titleAr;
    }

    public Offer titleAr(String titleAr) {
        this.setTitleAr(titleAr);
        return this;
    }

    public void setTitleAr(String titleAr) {
        this.titleAr = titleAr;
    }

    public String getSummaryEn() {
        return this.summaryEn;
    }

    public Offer summaryEn(String summaryEn) {
        this.setSummaryEn(summaryEn);
        return this;
    }

    public void setSummaryEn(String summaryEn) {
        this.summaryEn = summaryEn;
    }

    public String getSummaryAr() {
        return this.summaryAr;
    }

    public Offer summaryAr(String summaryAr) {
        this.setSummaryAr(summaryAr);
        return this;
    }

    public void setSummaryAr(String summaryAr) {
        this.summaryAr = summaryAr;
    }

    public OfferChannel getChannel() {
        return this.channel;
    }

    public Offer channel(OfferChannel channel) {
        this.setChannel(channel);
        return this;
    }

    public void setChannel(OfferChannel channel) {
        this.channel = channel;
    }

    public OfferCategory getCategory() {
        return this.category;
    }

    public Offer category(OfferCategory category) {
        this.setCategory(category);
        return this;
    }

    public void setCategory(OfferCategory category) {
        this.category = category;
    }

    public OfferCondition getCondition() {
        return this.condition;
    }

    public Offer condition(OfferCondition condition) {
        this.setCondition(condition);
        return this;
    }

    public void setCondition(OfferCondition condition) {
        this.condition = condition;
    }

    public BigDecimal getPrice() {
        return this.price;
    }

    public Offer price(BigDecimal price) {
        this.setPrice(price);
        return this;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public BigDecimal getOriginalPrice() {
        return this.originalPrice;
    }

    public Offer originalPrice(BigDecimal originalPrice) {
        this.setOriginalPrice(originalPrice);
        return this;
    }

    public void setOriginalPrice(BigDecimal originalPrice) {
        this.originalPrice = originalPrice;
    }

    public String getCurrency() {
        return this.currency;
    }

    public Offer currency(String currency) {
        this.setCurrency(currency);
        return this;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getExternalId() {
        return this.externalId;
    }

    public Offer externalId(String externalId) {
        this.setExternalId(externalId);
        return this;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public OfferStatus getStatus() {
        return this.status;
    }

    public Offer status(OfferStatus status) {
        this.setStatus(status);
        return this;
    }

    public void setStatus(OfferStatus status) {
        this.status = status;
    }

    public SourceTier getSourceTier() {
        return this.sourceTier;
    }

    public Offer sourceTier(SourceTier sourceTier) {
        this.setSourceTier(sourceTier);
        return this;
    }

    public void setSourceTier(SourceTier sourceTier) {
        this.sourceTier = sourceTier;
    }

    public DatasetTier getDatasetTier() {
        return this.datasetTier;
    }

    public Offer datasetTier(DatasetTier datasetTier) {
        this.setDatasetTier(datasetTier);
        return this;
    }

    public void setDatasetTier(DatasetTier datasetTier) {
        this.datasetTier = datasetTier == null ? DatasetTier.BACKGROUND : datasetTier;
    }

    public String getSourceUrl() {
        return this.sourceUrl;
    }

    public Offer sourceUrl(String sourceUrl) {
        this.setSourceUrl(sourceUrl);
        return this;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public Instant getLastVerifiedAt() {
        return this.lastVerifiedAt;
    }

    public Offer lastVerifiedAt(Instant lastVerifiedAt) {
        this.setLastVerifiedAt(lastVerifiedAt);
        return this;
    }

    public void setLastVerifiedAt(Instant lastVerifiedAt) {
        this.lastVerifiedAt = lastVerifiedAt;
    }

    public OfferConfidence getConfidence() {
        return this.confidence;
    }

    public Offer confidence(OfferConfidence confidence) {
        this.setConfidence(confidence);
        return this;
    }

    public void setConfidence(OfferConfidence confidence) {
        this.confidence = confidence;
    }

    public String getDeepLink() {
        return this.deepLink;
    }

    public Offer deepLink(String deepLink) {
        this.setDeepLink(deepLink);
        return this;
    }

    public void setDeepLink(String deepLink) {
        this.deepLink = deepLink;
    }

    public String getFlyerUrl() {
        return this.flyerUrl;
    }

    public Offer flyerUrl(String flyerUrl) {
        this.setFlyerUrl(flyerUrl);
        return this;
    }

    public void setFlyerUrl(String flyerUrl) {
        this.flyerUrl = flyerUrl;
    }

    public Integer getFlyerPages() {
        return this.flyerPages;
    }

    public Offer flyerPages(Integer flyerPages) {
        this.setFlyerPages(flyerPages);
        return this;
    }

    public void setFlyerPages(Integer flyerPages) {
        this.flyerPages = flyerPages;
    }

    public Merchant getMerchant() {
        return this.merchant;
    }

    public void setMerchant(Merchant merchant) {
        this.merchant = merchant;
        this.merchantId = merchant != null ? merchant.getId() : null;
    }

    public Offer merchant(Merchant merchant) {
        this.setMerchant(merchant);
        return this;
    }

    public Branch getBranch() {
        return this.branch;
    }

    public void setBranch(Branch branch) {
        this.branch = branch;
        this.branchId = branch != null ? branch.getId() : null;
    }

    public Offer branch(Branch branch) {
        this.setBranch(branch);
        return this;
    }

    public Set<OfferWindow> getWindowses() {
        return this.windowses;
    }

    public void setWindowses(Set<OfferWindow> offerWindows) {
        if (this.windowses != null) {
            this.windowses.forEach(i -> i.setOffer(null));
        }
        if (offerWindows != null) {
            offerWindows.forEach(i -> i.setOffer(this));
        }
        this.windowses = offerWindows;
    }

    public Offer windowses(Set<OfferWindow> offerWindows) {
        this.setWindowses(offerWindows);
        return this;
    }

    public Offer addWindows(OfferWindow offerWindow) {
        this.windowses.add(offerWindow);
        offerWindow.setOffer(this);
        return this;
    }

    public Offer removeWindows(OfferWindow offerWindow) {
        this.windowses.remove(offerWindow);
        offerWindow.setOffer(null);
        return this;
    }

    public Set<EligibilityRule> getEligibilityRuleses() {
        return this.eligibilityRuleses;
    }

    public void setEligibilityRuleses(Set<EligibilityRule> eligibilityRules) {
        if (this.eligibilityRuleses != null) {
            this.eligibilityRuleses.forEach(i -> i.setOffer(null));
        }
        if (eligibilityRules != null) {
            eligibilityRules.forEach(i -> i.setOffer(this));
        }
        this.eligibilityRuleses = eligibilityRules;
    }

    public Offer eligibilityRuleses(Set<EligibilityRule> eligibilityRules) {
        this.setEligibilityRuleses(eligibilityRules);
        return this;
    }

    public Offer addEligibilityRules(EligibilityRule eligibilityRule) {
        this.eligibilityRuleses.add(eligibilityRule);
        eligibilityRule.setOffer(this);
        return this;
    }

    public Offer removeEligibilityRules(EligibilityRule eligibilityRule) {
        this.eligibilityRuleses.remove(eligibilityRule);
        eligibilityRule.setOffer(null);
        return this;
    }

    public Set<CommitmentItem> getCommitmentItemses() {
        return this.commitmentItemses;
    }

    public void setCommitmentItemses(Set<CommitmentItem> commitmentItems) {
        if (this.commitmentItemses != null) {
            this.commitmentItemses.forEach(i -> i.setOffer(null));
        }
        if (commitmentItems != null) {
            commitmentItems.forEach(i -> i.setOffer(this));
        }
        this.commitmentItemses = commitmentItems;
    }

    public Offer commitmentItemses(Set<CommitmentItem> commitmentItems) {
        this.setCommitmentItemses(commitmentItems);
        return this;
    }

    public Offer addCommitmentItems(CommitmentItem commitmentItem) {
        this.commitmentItemses.add(commitmentItem);
        commitmentItem.setOffer(this);
        return this;
    }

    public Offer removeCommitmentItems(CommitmentItem commitmentItem) {
        this.commitmentItemses.remove(commitmentItem);
        commitmentItem.setOffer(null);
        return this;
    }

    public Set<SavingsEvent> getSavingsEventses() {
        return this.savingsEventses;
    }

    public void setSavingsEventses(Set<SavingsEvent> savingsEvents) {
        if (this.savingsEventses != null) {
            this.savingsEventses.forEach(i -> i.setOffer(null));
        }
        if (savingsEvents != null) {
            savingsEvents.forEach(i -> i.setOffer(this));
        }
        this.savingsEventses = savingsEvents;
    }

    public Offer savingsEventses(Set<SavingsEvent> savingsEvents) {
        this.setSavingsEventses(savingsEvents);
        return this;
    }

    public Offer addSavingsEvents(SavingsEvent savingsEvent) {
        this.savingsEventses.add(savingsEvent);
        savingsEvent.setOffer(this);
        return this;
    }

    public Offer removeSavingsEvents(SavingsEvent savingsEvent) {
        this.savingsEventses.remove(savingsEvent);
        savingsEvent.setOffer(null);
        return this;
    }

    public Long getMerchantId() {
        return this.merchantId;
    }

    public void setMerchantId(Long merchant) {
        this.merchantId = merchant;
    }

    public Long getBranchId() {
        return this.branchId;
    }

    public void setBranchId(Long branch) {
        this.branchId = branch;
    }

    public Instant getExpiredAt() {
        return this.expiredAt;
    }

    public Offer expiredAt(Instant expiredAt) {
        this.setExpiredAt(expiredAt);
        return this;
    }

    public void setExpiredAt(Instant expiredAt) {
        this.expiredAt = expiredAt;
    }

    public Instant getWithdrawnAt() {
        return this.withdrawnAt;
    }

    public Offer withdrawnAt(Instant withdrawnAt) {
        this.setWithdrawnAt(withdrawnAt);
        return this;
    }

    public void setWithdrawnAt(Instant withdrawnAt) {
        this.withdrawnAt = withdrawnAt;
    }

    public Instant getLastSeenAt() {
        return this.lastSeenAt;
    }

    public Offer lastSeenAt(Instant lastSeenAt) {
        this.setLastSeenAt(lastSeenAt);
        return this;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public String getSourceId() {
        return this.sourceId;
    }

    public Offer sourceId(String sourceId) {
        this.setSourceId(sourceId);
        return this;
    }

    public void setSourceId(String sourceId) {
        this.sourceId = sourceId;
    }

    public String getSourceName() {
        return this.sourceName;
    }

    public Offer sourceName(String sourceName) {
        this.setSourceName(sourceName);
        return this;
    }

    public void setSourceName(String sourceName) {
        this.sourceName = sourceName;
    }

    public String getSourceLicense() {
        return this.sourceLicense;
    }

    public Offer sourceLicense(String sourceLicense) {
        this.setSourceLicense(sourceLicense);
        return this;
    }

    public void setSourceLicense(String sourceLicense) {
        this.sourceLicense = sourceLicense;
    }

    public String getSourceAttributionUrl() {
        return this.sourceAttributionUrl;
    }

    public Offer sourceAttributionUrl(String sourceAttributionUrl) {
        this.setSourceAttributionUrl(sourceAttributionUrl);
        return this;
    }

    public void setSourceAttributionUrl(String sourceAttributionUrl) {
        this.sourceAttributionUrl = sourceAttributionUrl;
    }

    public Integer getSourcePriority() {
        return this.sourcePriority;
    }

    public Offer sourcePriority(Integer sourcePriority) {
        this.setSourcePriority(sourcePriority);
        return this;
    }

    public void setSourcePriority(Integer sourcePriority) {
        this.sourcePriority = sourcePriority;
    }

    public String getCountryCode() {
        return this.countryCode;
    }

    public Offer countryCode(String countryCode) {
        this.setCountryCode(countryCode);
        return this;
    }

    public void setCountryCode(String countryCode) {
        this.countryCode = countryCode;
    }

    public String getMarketScope() {
        return this.marketScope;
    }

    public Offer marketScope(String marketScope) {
        this.setMarketScope(marketScope);
        return this;
    }

    public void setMarketScope(String marketScope) {
        this.marketScope = marketScope;
    }

    public String getCityKey() {
        return this.cityKey;
    }

    public Offer cityKey(String cityKey) {
        this.setCityKey(cityKey);
        return this;
    }

    public void setCityKey(String cityKey) {
        this.cityKey = cityKey;
    }

    public String getPromoCode() {
        return this.promoCode;
    }

    public Offer promoCode(String promoCode) {
        this.setPromoCode(promoCode);
        return this;
    }

    public void setPromoCode(String promoCode) {
        this.promoCode = promoCode;
    }

    public OfferBenefitType getBenefitType() {
        return this.benefitType;
    }

    public Offer benefitType(OfferBenefitType benefitType) {
        this.setBenefitType(benefitType);
        return this;
    }

    public void setBenefitType(OfferBenefitType benefitType) {
        this.benefitType = benefitType;
    }

    public BigDecimal getBenefitValue() {
        return this.benefitValue;
    }

    public Offer benefitValue(BigDecimal benefitValue) {
        this.setBenefitValue(benefitValue);
        return this;
    }

    public void setBenefitValue(BigDecimal benefitValue) {
        this.benefitValue = benefitValue;
    }

    public String getDedupeKey() {
        return this.dedupeKey;
    }

    public Offer dedupeKey(String dedupeKey) {
        this.setDedupeKey(dedupeKey);
        return this;
    }

    public void setDedupeKey(String dedupeKey) {
        this.dedupeKey = dedupeKey;
    }

    public Instant getLastObservedAt() {
        return this.lastObservedAt;
    }

    public Offer lastObservedAt(Instant lastObservedAt) {
        this.setLastObservedAt(lastObservedAt);
        return this;
    }

    public void setLastObservedAt(Instant lastObservedAt) {
        this.lastObservedAt = lastObservedAt;
    }

    public String getDedupeKeyV2() {
        return this.dedupeKeyV2;
    }

    public Offer dedupeKeyV2(String dedupeKeyV2) {
        this.setDedupeKeyV2(dedupeKeyV2);
        return this;
    }

    public void setDedupeKeyV2(String dedupeKeyV2) {
        this.dedupeKeyV2 = dedupeKeyV2;
    }

    public String getAffiliateMerchant() {
        return this.affiliateMerchant;
    }

    public Offer affiliateMerchant(String affiliateMerchant) {
        this.setAffiliateMerchant(affiliateMerchant);
        return this;
    }

    public void setAffiliateMerchant(String affiliateMerchant) {
        this.affiliateMerchant = affiliateMerchant;
    }

    public String getAffiliateProgram() {
        return this.affiliateProgram;
    }

    public Offer affiliateProgram(String affiliateProgram) {
        this.setAffiliateProgram(affiliateProgram);
        return this;
    }

    public void setAffiliateProgram(String affiliateProgram) {
        this.affiliateProgram = affiliateProgram;
    }

    public String getAffiliateDestinationUrl() {
        return this.affiliateDestinationUrl;
    }

    public Offer affiliateDestinationUrl(String affiliateDestinationUrl) {
        this.setAffiliateDestinationUrl(affiliateDestinationUrl);
        return this;
    }

    public void setAffiliateDestinationUrl(String affiliateDestinationUrl) {
        this.affiliateDestinationUrl = affiliateDestinationUrl;
    }

    public String getAffiliateCouponCode() {
        return this.affiliateCouponCode;
    }

    public Offer affiliateCouponCode(String affiliateCouponCode) {
        this.setAffiliateCouponCode(affiliateCouponCode);
        return this;
    }

    public void setAffiliateCouponCode(String affiliateCouponCode) {
        this.affiliateCouponCode = affiliateCouponCode;
    }

    public String getAffiliateCommissionType() {
        return this.affiliateCommissionType;
    }

    public Offer affiliateCommissionType(String affiliateCommissionType) {
        this.setAffiliateCommissionType(affiliateCommissionType);
        return this;
    }

    public void setAffiliateCommissionType(String affiliateCommissionType) {
        this.affiliateCommissionType = affiliateCommissionType;
    }

    public BigDecimal getAffiliateCommissionRate() {
        return this.affiliateCommissionRate;
    }

    public Offer affiliateCommissionRate(BigDecimal affiliateCommissionRate) {
        this.setAffiliateCommissionRate(affiliateCommissionRate);
        return this;
    }

    public void setAffiliateCommissionRate(BigDecimal affiliateCommissionRate) {
        this.affiliateCommissionRate = affiliateCommissionRate;
    }

    public Integer getAffiliateCookieWindowDays() {
        return this.affiliateCookieWindowDays;
    }

    public Offer affiliateCookieWindowDays(Integer affiliateCookieWindowDays) {
        this.setAffiliateCookieWindowDays(affiliateCookieWindowDays);
        return this;
    }

    public void setAffiliateCookieWindowDays(Integer affiliateCookieWindowDays) {
        this.affiliateCookieWindowDays = affiliateCookieWindowDays;
    }

    public Boolean getAffiliateDisclosure() {
        return this.affiliateDisclosure;
    }

    public Offer affiliateDisclosure(Boolean affiliateDisclosure) {
        this.setAffiliateDisclosure(affiliateDisclosure);
        return this;
    }

    public void setAffiliateDisclosure(Boolean affiliateDisclosure) {
        this.affiliateDisclosure = affiliateDisclosure == null ? Boolean.FALSE : affiliateDisclosure;
    }

    public Instant getAffiliateLastVerifiedAt() {
        return this.affiliateLastVerifiedAt;
    }

    public Offer affiliateLastVerifiedAt(Instant affiliateLastVerifiedAt) {
        this.setAffiliateLastVerifiedAt(affiliateLastVerifiedAt);
        return this;
    }

    public void setAffiliateLastVerifiedAt(Instant affiliateLastVerifiedAt) {
        this.affiliateLastVerifiedAt = affiliateLastVerifiedAt;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Offer)) {
            return false;
        }
        return getId() != null && getId().equals(((Offer) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "Offer{" +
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
            ", sourceId='" + getSourceId() + "'" +
            ", sourceName='" + getSourceName() + "'" +
            ", sourceLicense='" + getSourceLicense() + "'" +
            ", sourceAttributionUrl='" + getSourceAttributionUrl() + "'" +
            ", sourcePriority=" + getSourcePriority() +
            ", countryCode='" + getCountryCode() + "'" +
            ", marketScope='" + getMarketScope() + "'" +
            ", cityKey='" + getCityKey() + "'" +
            ", promoCode='" + getPromoCode() + "'" +
            ", benefitType='" + getBenefitType() + "'" +
            ", benefitValue=" + getBenefitValue() +
            ", dedupeKey='" + getDedupeKey() + "'" +
            ", lastObservedAt='" + getLastObservedAt() + "'" +
            ", dedupeKeyV2='" + getDedupeKeyV2() + "'" +
            ", affiliateMerchant='" + getAffiliateMerchant() + "'" +
            ", affiliateProgram='" + getAffiliateProgram() + "'" +
            ", affiliateDestinationUrl='" + getAffiliateDestinationUrl() + "'" +
            ", affiliateCouponCode='" + getAffiliateCouponCode() + "'" +
            ", affiliateCommissionType='" + getAffiliateCommissionType() + "'" +
            ", affiliateCommissionRate=" + getAffiliateCommissionRate() +
            ", affiliateCookieWindowDays=" + getAffiliateCookieWindowDays() +
            ", affiliateDisclosure='" + getAffiliateDisclosure() + "'" +
            ", affiliateLastVerifiedAt='" + getAffiliateLastVerifiedAt() + "'" +
            "}";
    }
}
