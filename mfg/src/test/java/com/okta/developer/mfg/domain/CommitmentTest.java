package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.CommitmentItemTestSamples.*;
import static com.okta.developer.mfg.domain.CommitmentTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CommitmentTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(Commitment.class);
        Commitment commitment1 = getCommitmentSample1();
        Commitment commitment2 = new Commitment();
        assertThat(commitment1).isNotEqualTo(commitment2);

        commitment2.setId(commitment1.getId());
        assertThat(commitment1).isEqualTo(commitment2);

        commitment2 = getCommitmentSample2();
        assertThat(commitment1).isNotEqualTo(commitment2);
    }

    @Test
    void itemsTest() {
        Commitment commitment = getCommitmentRandomSampleGenerator();
        CommitmentItem commitmentItemBack = getCommitmentItemRandomSampleGenerator();

        commitment.addItems(commitmentItemBack);
        assertThat(commitment.getItemses()).containsOnly(commitmentItemBack);
        assertThat(commitmentItemBack.getCommitment()).isEqualTo(commitment);

        commitment.removeItems(commitmentItemBack);
        assertThat(commitment.getItemses()).doesNotContain(commitmentItemBack);
        assertThat(commitmentItemBack.getCommitment()).isNull();

        commitment.itemses(new HashSet<>(Set.of(commitmentItemBack)));
        assertThat(commitment.getItemses()).containsOnly(commitmentItemBack);
        assertThat(commitmentItemBack.getCommitment()).isEqualTo(commitment);

        commitment.setItemses(new HashSet<>());
        assertThat(commitment.getItemses()).doesNotContain(commitmentItemBack);
        assertThat(commitmentItemBack.getCommitment()).isNull();
    }
}
