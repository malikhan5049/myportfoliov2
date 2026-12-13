package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class EligibilityRuleDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(EligibilityRuleDTO.class);
        EligibilityRuleDTO eligibilityRuleDTO1 = new EligibilityRuleDTO();
        eligibilityRuleDTO1.setId(1L);
        EligibilityRuleDTO eligibilityRuleDTO2 = new EligibilityRuleDTO();
        assertThat(eligibilityRuleDTO1).isNotEqualTo(eligibilityRuleDTO2);
        eligibilityRuleDTO2.setId(eligibilityRuleDTO1.getId());
        assertThat(eligibilityRuleDTO1).isEqualTo(eligibilityRuleDTO2);
        eligibilityRuleDTO2.setId(2L);
        assertThat(eligibilityRuleDTO1).isNotEqualTo(eligibilityRuleDTO2);
        eligibilityRuleDTO1.setId(null);
        assertThat(eligibilityRuleDTO1).isNotEqualTo(eligibilityRuleDTO2);
    }
}
