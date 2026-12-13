package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class BudgetEnvelopeDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(BudgetEnvelopeDTO.class);
        BudgetEnvelopeDTO budgetEnvelopeDTO1 = new BudgetEnvelopeDTO();
        budgetEnvelopeDTO1.setId(1L);
        BudgetEnvelopeDTO budgetEnvelopeDTO2 = new BudgetEnvelopeDTO();
        assertThat(budgetEnvelopeDTO1).isNotEqualTo(budgetEnvelopeDTO2);
        budgetEnvelopeDTO2.setId(budgetEnvelopeDTO1.getId());
        assertThat(budgetEnvelopeDTO1).isEqualTo(budgetEnvelopeDTO2);
        budgetEnvelopeDTO2.setId(2L);
        assertThat(budgetEnvelopeDTO1).isNotEqualTo(budgetEnvelopeDTO2);
        budgetEnvelopeDTO1.setId(null);
        assertThat(budgetEnvelopeDTO1).isNotEqualTo(budgetEnvelopeDTO2);
    }
}
