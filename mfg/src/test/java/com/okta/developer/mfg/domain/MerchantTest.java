package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.BranchTestSamples.*;
import static com.okta.developer.mfg.domain.MerchantTestSamples.*;
import static com.okta.developer.mfg.domain.OfferTestSamples.*;
import static com.okta.developer.mfg.domain.PreferenceSignalTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MerchantTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(Merchant.class);
        Merchant merchant1 = getMerchantSample1();
        Merchant merchant2 = new Merchant();
        assertThat(merchant1).isNotEqualTo(merchant2);

        merchant2.setId(merchant1.getId());
        assertThat(merchant1).isEqualTo(merchant2);

        merchant2 = getMerchantSample2();
        assertThat(merchant1).isNotEqualTo(merchant2);
    }

    @Test
    void branchesTest() {
        Merchant merchant = getMerchantRandomSampleGenerator();
        Branch branchBack = getBranchRandomSampleGenerator();

        merchant.addBranches(branchBack);
        assertThat(merchant.getBrancheses()).containsOnly(branchBack);
        assertThat(branchBack.getMerchant()).isEqualTo(merchant);

        merchant.removeBranches(branchBack);
        assertThat(merchant.getBrancheses()).doesNotContain(branchBack);
        assertThat(branchBack.getMerchant()).isNull();

        merchant.brancheses(new HashSet<>(Set.of(branchBack)));
        assertThat(merchant.getBrancheses()).containsOnly(branchBack);
        assertThat(branchBack.getMerchant()).isEqualTo(merchant);

        merchant.setBrancheses(new HashSet<>());
        assertThat(merchant.getBrancheses()).doesNotContain(branchBack);
        assertThat(branchBack.getMerchant()).isNull();
    }

    @Test
    void offersTest() {
        Merchant merchant = getMerchantRandomSampleGenerator();
        Offer offerBack = getOfferRandomSampleGenerator();

        merchant.addOffers(offerBack);
        assertThat(merchant.getOfferses()).containsOnly(offerBack);
        assertThat(offerBack.getMerchant()).isEqualTo(merchant);

        merchant.removeOffers(offerBack);
        assertThat(merchant.getOfferses()).doesNotContain(offerBack);
        assertThat(offerBack.getMerchant()).isNull();

        merchant.offerses(new HashSet<>(Set.of(offerBack)));
        assertThat(merchant.getOfferses()).containsOnly(offerBack);
        assertThat(offerBack.getMerchant()).isEqualTo(merchant);

        merchant.setOfferses(new HashSet<>());
        assertThat(merchant.getOfferses()).doesNotContain(offerBack);
        assertThat(offerBack.getMerchant()).isNull();
    }

    @Test
    void preferenceSignalsTest() {
        Merchant merchant = getMerchantRandomSampleGenerator();
        PreferenceSignal preferenceSignalBack = getPreferenceSignalRandomSampleGenerator();

        merchant.addPreferenceSignals(preferenceSignalBack);
        assertThat(merchant.getPreferenceSignalses()).containsOnly(preferenceSignalBack);
        assertThat(preferenceSignalBack.getMerchant()).isEqualTo(merchant);

        merchant.removePreferenceSignals(preferenceSignalBack);
        assertThat(merchant.getPreferenceSignalses()).doesNotContain(preferenceSignalBack);
        assertThat(preferenceSignalBack.getMerchant()).isNull();

        merchant.preferenceSignalses(new HashSet<>(Set.of(preferenceSignalBack)));
        assertThat(merchant.getPreferenceSignalses()).containsOnly(preferenceSignalBack);
        assertThat(preferenceSignalBack.getMerchant()).isEqualTo(merchant);

        merchant.setPreferenceSignalses(new HashSet<>());
        assertThat(merchant.getPreferenceSignalses()).doesNotContain(preferenceSignalBack);
        assertThat(preferenceSignalBack.getMerchant()).isNull();
    }
}
