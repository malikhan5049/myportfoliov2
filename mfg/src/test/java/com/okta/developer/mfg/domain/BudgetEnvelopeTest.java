package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.BudgetEnvelopeTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class BudgetEnvelopeTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(BudgetEnvelope.class);
        BudgetEnvelope budgetEnvelope1 = getBudgetEnvelopeSample1();
        BudgetEnvelope budgetEnvelope2 = new BudgetEnvelope();
        assertThat(budgetEnvelope1).isNotEqualTo(budgetEnvelope2);

        budgetEnvelope2.setId(budgetEnvelope1.getId());
        assertThat(budgetEnvelope1).isEqualTo(budgetEnvelope2);

        budgetEnvelope2 = getBudgetEnvelopeSample2();
        assertThat(budgetEnvelope1).isNotEqualTo(budgetEnvelope2);
    }
}
