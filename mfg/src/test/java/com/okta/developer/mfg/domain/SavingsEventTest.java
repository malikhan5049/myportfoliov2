package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.CommitmentItemTestSamples.*;
import static com.okta.developer.mfg.domain.OfferTestSamples.*;
import static com.okta.developer.mfg.domain.SavingsEventTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class SavingsEventTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(SavingsEvent.class);
        SavingsEvent savingsEvent1 = getSavingsEventSample1();
        SavingsEvent savingsEvent2 = new SavingsEvent();
        assertThat(savingsEvent1).isNotEqualTo(savingsEvent2);

        savingsEvent2.setId(savingsEvent1.getId());
        assertThat(savingsEvent1).isEqualTo(savingsEvent2);

        savingsEvent2 = getSavingsEventSample2();
        assertThat(savingsEvent1).isNotEqualTo(savingsEvent2);
    }

    @Test
    void commitmentItemTest() {
        SavingsEvent savingsEvent = getSavingsEventRandomSampleGenerator();
        CommitmentItem commitmentItemBack = getCommitmentItemRandomSampleGenerator();

        savingsEvent.setCommitmentItem(commitmentItemBack);
        assertThat(savingsEvent.getCommitmentItem()).isEqualTo(commitmentItemBack);

        savingsEvent.commitmentItem(null);
        assertThat(savingsEvent.getCommitmentItem()).isNull();
    }

    @Test
    void offerTest() {
        SavingsEvent savingsEvent = getSavingsEventRandomSampleGenerator();
        Offer offerBack = getOfferRandomSampleGenerator();

        savingsEvent.setOffer(offerBack);
        assertThat(savingsEvent.getOffer()).isEqualTo(offerBack);

        savingsEvent.offer(null);
        assertThat(savingsEvent.getOffer()).isNull();
    }
}
