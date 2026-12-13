package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.BranchTestSamples.*;
import static com.okta.developer.mfg.domain.MerchantTestSamples.*;
import static com.okta.developer.mfg.domain.OfferTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BranchTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(Branch.class);
        Branch branch1 = getBranchSample1();
        Branch branch2 = new Branch();
        assertThat(branch1).isNotEqualTo(branch2);

        branch2.setId(branch1.getId());
        assertThat(branch1).isEqualTo(branch2);

        branch2 = getBranchSample2();
        assertThat(branch1).isNotEqualTo(branch2);
    }

    @Test
    void merchantTest() {
        Branch branch = getBranchRandomSampleGenerator();
        Merchant merchantBack = getMerchantRandomSampleGenerator();

        branch.setMerchant(merchantBack);
        assertThat(branch.getMerchant()).isEqualTo(merchantBack);

        branch.merchant(null);
        assertThat(branch.getMerchant()).isNull();
    }

    @Test
    void offersTest() {
        Branch branch = getBranchRandomSampleGenerator();
        Offer offerBack = getOfferRandomSampleGenerator();

        branch.addOffers(offerBack);
        assertThat(branch.getOfferses()).containsOnly(offerBack);
        assertThat(offerBack.getBranch()).isEqualTo(branch);

        branch.removeOffers(offerBack);
        assertThat(branch.getOfferses()).doesNotContain(offerBack);
        assertThat(offerBack.getBranch()).isNull();

        branch.offerses(new HashSet<>(Set.of(offerBack)));
        assertThat(branch.getOfferses()).containsOnly(offerBack);
        assertThat(offerBack.getBranch()).isEqualTo(branch);

        branch.setOfferses(new HashSet<>());
        assertThat(branch.getOfferses()).doesNotContain(offerBack);
        assertThat(offerBack.getBranch()).isNull();
    }
}
