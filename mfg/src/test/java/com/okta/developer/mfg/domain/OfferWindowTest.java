package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.OfferTestSamples.*;
import static com.okta.developer.mfg.domain.OfferWindowTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class OfferWindowTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(OfferWindow.class);
        OfferWindow offerWindow1 = getOfferWindowSample1();
        OfferWindow offerWindow2 = new OfferWindow();
        assertThat(offerWindow1).isNotEqualTo(offerWindow2);

        offerWindow2.setId(offerWindow1.getId());
        assertThat(offerWindow1).isEqualTo(offerWindow2);

        offerWindow2 = getOfferWindowSample2();
        assertThat(offerWindow1).isNotEqualTo(offerWindow2);
    }

    @Test
    void offerTest() {
        OfferWindow offerWindow = getOfferWindowRandomSampleGenerator();
        Offer offerBack = getOfferRandomSampleGenerator();

        offerWindow.setOffer(offerBack);
        assertThat(offerWindow.getOffer()).isEqualTo(offerBack);

        offerWindow.offer(null);
        assertThat(offerWindow.getOffer()).isNull();
    }
}
