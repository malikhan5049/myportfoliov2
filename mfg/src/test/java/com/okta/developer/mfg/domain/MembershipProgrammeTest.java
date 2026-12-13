package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.EligibilityRuleTestSamples.*;
import static com.okta.developer.mfg.domain.MembershipProgrammeTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MembershipProgrammeTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(MembershipProgramme.class);
        MembershipProgramme membershipProgramme1 = getMembershipProgrammeSample1();
        MembershipProgramme membershipProgramme2 = new MembershipProgramme();
        assertThat(membershipProgramme1).isNotEqualTo(membershipProgramme2);

        membershipProgramme2.setId(membershipProgramme1.getId());
        assertThat(membershipProgramme1).isEqualTo(membershipProgramme2);

        membershipProgramme2 = getMembershipProgrammeSample2();
        assertThat(membershipProgramme1).isNotEqualTo(membershipProgramme2);
    }

    @Test
    void eligibilityRulesTest() {
        MembershipProgramme membershipProgramme = getMembershipProgrammeRandomSampleGenerator();
        EligibilityRule eligibilityRuleBack = getEligibilityRuleRandomSampleGenerator();

        membershipProgramme.addEligibilityRules(eligibilityRuleBack);
        assertThat(membershipProgramme.getEligibilityRuleses()).containsOnly(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getProgramme()).isEqualTo(membershipProgramme);

        membershipProgramme.removeEligibilityRules(eligibilityRuleBack);
        assertThat(membershipProgramme.getEligibilityRuleses()).doesNotContain(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getProgramme()).isNull();

        membershipProgramme.eligibilityRuleses(new HashSet<>(Set.of(eligibilityRuleBack)));
        assertThat(membershipProgramme.getEligibilityRuleses()).containsOnly(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getProgramme()).isEqualTo(membershipProgramme);

        membershipProgramme.setEligibilityRuleses(new HashSet<>());
        assertThat(membershipProgramme.getEligibilityRuleses()).doesNotContain(eligibilityRuleBack);
        assertThat(eligibilityRuleBack.getProgramme()).isNull();
    }
}
