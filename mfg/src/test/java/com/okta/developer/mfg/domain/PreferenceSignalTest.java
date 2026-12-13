package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.MerchantTestSamples.*;
import static com.okta.developer.mfg.domain.PreferenceSignalTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class PreferenceSignalTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(PreferenceSignal.class);
        PreferenceSignal preferenceSignal1 = getPreferenceSignalSample1();
        PreferenceSignal preferenceSignal2 = new PreferenceSignal();
        assertThat(preferenceSignal1).isNotEqualTo(preferenceSignal2);

        preferenceSignal2.setId(preferenceSignal1.getId());
        assertThat(preferenceSignal1).isEqualTo(preferenceSignal2);

        preferenceSignal2 = getPreferenceSignalSample2();
        assertThat(preferenceSignal1).isNotEqualTo(preferenceSignal2);
    }

    @Test
    void merchantTest() {
        PreferenceSignal preferenceSignal = getPreferenceSignalRandomSampleGenerator();
        Merchant merchantBack = getMerchantRandomSampleGenerator();

        preferenceSignal.setMerchant(merchantBack);
        assertThat(preferenceSignal.getMerchant()).isEqualTo(merchantBack);

        preferenceSignal.merchant(null);
        assertThat(preferenceSignal.getMerchant()).isNull();
    }
}
