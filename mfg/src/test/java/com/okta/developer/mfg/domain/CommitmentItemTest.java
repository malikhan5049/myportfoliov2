package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.CommitmentItemTestSamples.*;
import static com.okta.developer.mfg.domain.CommitmentTestSamples.*;
import static com.okta.developer.mfg.domain.OfferTestSamples.*;
import static com.okta.developer.mfg.domain.SavingsEventTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CommitmentItemTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(CommitmentItem.class);
        CommitmentItem commitmentItem1 = getCommitmentItemSample1();
        CommitmentItem commitmentItem2 = new CommitmentItem();
        assertThat(commitmentItem1).isNotEqualTo(commitmentItem2);

        commitmentItem2.setId(commitmentItem1.getId());
        assertThat(commitmentItem1).isEqualTo(commitmentItem2);

        commitmentItem2 = getCommitmentItemSample2();
        assertThat(commitmentItem1).isNotEqualTo(commitmentItem2);
    }

    @Test
    void commitmentTest() {
        CommitmentItem commitmentItem = getCommitmentItemRandomSampleGenerator();
        Commitment commitmentBack = getCommitmentRandomSampleGenerator();

        commitmentItem.setCommitment(commitmentBack);
        assertThat(commitmentItem.getCommitment()).isEqualTo(commitmentBack);

        commitmentItem.commitment(null);
        assertThat(commitmentItem.getCommitment()).isNull();
    }

    @Test
    void offerTest() {
        CommitmentItem commitmentItem = getCommitmentItemRandomSampleGenerator();
        Offer offerBack = getOfferRandomSampleGenerator();

        commitmentItem.setOffer(offerBack);
        assertThat(commitmentItem.getOffer()).isEqualTo(offerBack);

        commitmentItem.offer(null);
        assertThat(commitmentItem.getOffer()).isNull();
    }

    @Test
    void savingsEventsTest() {
        CommitmentItem commitmentItem = getCommitmentItemRandomSampleGenerator();
        SavingsEvent savingsEventBack = getSavingsEventRandomSampleGenerator();

        commitmentItem.addSavingsEvents(savingsEventBack);
        assertThat(commitmentItem.getSavingsEventses()).containsOnly(savingsEventBack);
        assertThat(savingsEventBack.getCommitmentItem()).isEqualTo(commitmentItem);

        commitmentItem.removeSavingsEvents(savingsEventBack);
        assertThat(commitmentItem.getSavingsEventses()).doesNotContain(savingsEventBack);
        assertThat(savingsEventBack.getCommitmentItem()).isNull();

        commitmentItem.savingsEventses(new HashSet<>(Set.of(savingsEventBack)));
        assertThat(commitmentItem.getSavingsEventses()).containsOnly(savingsEventBack);
        assertThat(savingsEventBack.getCommitmentItem()).isEqualTo(commitmentItem);

        commitmentItem.setSavingsEventses(new HashSet<>());
        assertThat(commitmentItem.getSavingsEventses()).doesNotContain(savingsEventBack);
        assertThat(savingsEventBack.getCommitmentItem()).isNull();
    }
}
