package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.CardProductTestSamples.*;
import static com.okta.developer.mfg.domain.EligibilityRuleTestSamples.*;
import static com.okta.developer.mfg.domain.MembershipProgrammeTestSamples.*;
import static com.okta.developer.mfg.domain.OfferTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class EligibilityRuleTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(EligibilityRule.class);
        EligibilityRule eligibilityRule1 = getEligibilityRuleSample1();
        EligibilityRule eligibilityRule2 = new EligibilityRule();
        assertThat(eligibilityRule1).isNotEqualTo(eligibilityRule2);

        eligibilityRule2.setId(eligibilityRule1.getId());
        assertThat(eligibilityRule1).isEqualTo(eligibilityRule2);

        eligibilityRule2 = getEligibilityRuleSample2();
        assertThat(eligibilityRule1).isNotEqualTo(eligibilityRule2);
    }

    @Test
    void offerTest() {
        EligibilityRule eligibilityRule = getEligibilityRuleRandomSampleGenerator();
        Offer offerBack = getOfferRandomSampleGenerator();

        eligibilityRule.setOffer(offerBack);
        assertThat(eligibilityRule.getOffer()).isEqualTo(offerBack);

        eligibilityRule.offer(null);
        assertThat(eligibilityRule.getOffer()).isNull();
    }

    @Test
    void cardProductTest() {
        EligibilityRule eligibilityRule = getEligibilityRuleRandomSampleGenerator();
        CardProduct cardProductBack = getCardProductRandomSampleGenerator();

        eligibilityRule.setCardProduct(cardProductBack);
        assertThat(eligibilityRule.getCardProduct()).isEqualTo(cardProductBack);

        eligibilityRule.cardProduct(null);
        assertThat(eligibilityRule.getCardProduct()).isNull();
    }

    @Test
    void programmeTest() {
        EligibilityRule eligibilityRule = getEligibilityRuleRandomSampleGenerator();
        MembershipProgramme membershipProgrammeBack = getMembershipProgrammeRandomSampleGenerator();

        eligibilityRule.setProgramme(membershipProgrammeBack);
        assertThat(eligibilityRule.getProgramme()).isEqualTo(membershipProgrammeBack);

        eligibilityRule.programme(null);
        assertThat(eligibilityRule.getProgramme()).isNull();
    }
}
