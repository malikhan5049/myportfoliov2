package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.BranchTestSamples.*;
import static com.okta.developer.mfg.domain.CommitmentItemTestSamples.*;
import static com.okta.developer.mfg.domain.EligibilityRuleTestSamples.*;
import static com.okta.developer.mfg.domain.MerchantTestSamples.*;
import static com.okta.developer.mfg.domain.OfferTestSamples.*;
import static com.okta.developer.mfg.domain.OfferWindowTestSamples.*;
import static com.okta.developer.mfg.domain.SavingsEventTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OfferTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(Offer.class);
        Offer offer1 = getOfferSample1();
        Offer offer2 = new Offer();
        assertThat(offer1).isNotEqualTo(offer2);

        offer2.setId(offer1.getId());
        assertThat(offer1).isEqualTo(offer2);

        offer2 = getOfferSample2();
        assertThat(offer1).isNotEqualTo(offer2);
    }

    @Test
    void merchantTest() {
        Offer offer = getOfferRandomSampleGenerator();
        Merchant merchantBack = getMerchantRandomSampleGenerator();

        offer.setMerchant(merchantBack);
        assertThat(offer.getMerchant()).isEqualTo(merchantBack);

        offer.merchant(null);
        assertThat(offer.getMerchant()).isNull();
    }

    @Test
    void branchTest() {
        Offer offer = getOfferRandomSampleGenerator();
        Branch branchBack = getBranchRandomSampleGenerator();

        offer.setBranch(branchBack);
        assertThat(offer.getBranch()).isEqualTo(branchBack);

        offer.branch(null);
        assertThat(offer.getBranch()).isNull();
    }

    @Test
    void windowsTest() {
        Offer offer = getOfferRandomSampleGenerator();
        OfferWindow offerWindowBack = getOfferWindowRandomSampleGenerator();

        offer.addWindows(offerWindowBack);
        assertThat(offer.getWindowses()).containsOnly(offerWindowBack);
        assertThat(offerWindowBack.getOffer()).isEqualTo(offer);

        offer.removeWindows(offerWindowBack);
        assertThat(offer.getWindowses()).doesNotContain(offerWindowBack);
        assertThat(offerWindowBack.getOffer()).isNull();

        offer.windowses(new HashSet<>(Set.of(offerWindowBack)));
        assertThat(offer.getWindowses()).containsOnly(offerWindowBack);
        assertThat(offerWindowBack.getOffer()).isEqualTo(offer);

        offer.setWindowses(new HashSet<>());
        assertThat(offer.getWindowses()).doesNotContain(offerWindowBack);
        assertThat(offerWindowBack.getOffer()).isNull();
    }

    @Test
    void eligibilityRulesTest() {
        Offer offer = getOfferRandomSampleGenerator();
        EligibilityRule eligibilityRuleBack = getEligibilityRuleRandomSampleGenerator();

        offer.addEligibilityRules(eligibilityRuleBack);
        assertThat(offer.getEligibilityRuleses()).containsOnly(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getOffer()).isEqualTo(offer);

        offer.removeEligibilityRules(eligibilityRuleBack);
        assertThat(offer.getEligibilityRuleses()).doesNotContain(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getOffer()).isNull();

        offer.eligibilityRuleses(new HashSet<>(Set.of(eligibilityRuleBack)));
        assertThat(offer.getEligibilityRuleses()).containsOnly(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getOffer()).isEqualTo(offer);

        offer.setEligibilityRuleses(new HashSet<>());
        assertThat(offer.getEligibilityRuleses()).doesNotContain(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getOffer()).isNull();
    }

    @Test
    void commitmentItemsTest() {
        Offer offer = getOfferRandomSampleGenerator();
        CommitmentItem commitmentItemBack = getCommitmentItemRandomSampleGenerator();

        offer.addCommitmentItems(commitmentItemBack);
        assertThat(offer.getCommitmentItemses()).containsOnly(commitmentItemBack);
        assertThat(commitmentItemBack.getOffer()).isEqualTo(offer);

        offer.removeCommitmentItems(commitmentItemBack);
        assertThat(offer.getCommitmentItemses()).doesNotContain(commitmentItemBack);
        assertThat(commitmentItemBack.getOffer()).isNull();

        offer.commitmentItemses(new HashSet<>(Set.of(commitmentItemBack)));
        assertThat(offer.getCommitmentItemses()).containsOnly(commitmentItemBack);
        assertThat(commitmentItemBack.getOffer()).isEqualTo(offer);

        offer.setCommitmentItemses(new HashSet<>());
        assertThat(offer.getCommitmentItemses()).doesNotContain(commitmentItemBack);
        assertThat(commitmentItemBack.getOffer()).isNull();
    }

    @Test
    void savingsEventsTest() {
        Offer offer = getOfferRandomSampleGenerator();
        SavingsEvent savingsEventBack = getSavingsEventRandomSampleGenerator();

        offer.addSavingsEvents(savingsEventBack);
        assertThat(offer.getSavingsEventses()).containsOnly(savingsEventBack);
        assertThat(savingsEventBack.getOffer()).isEqualTo(offer);

        offer.removeSavingsEvents(savingsEventBack);
        assertThat(offer.getSavingsEventses()).doesNotContain(savingsEventBack);
        assertThat(savingsEventBack.getOffer()).isNull();

        offer.savingsEventses(new HashSet<>(Set.of(savingsEventBack)));
        assertThat(offer.getSavingsEventses()).containsOnly(savingsEventBack);
        assertThat(savingsEventBack.getOffer()).isEqualTo(offer);

        offer.setSavingsEventses(new HashSet<>());
        assertThat(offer.getSavingsEventses()).doesNotContain(savingsEventBack);
        assertThat(savingsEventBack.getOffer()).isNull();
    }
}
