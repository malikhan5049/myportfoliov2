package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class SavingsEventDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(SavingsEventDTO.class);
        SavingsEventDTO savingsEventDTO1 = new SavingsEventDTO();
        savingsEventDTO1.setId(1L);
        SavingsEventDTO savingsEventDTO2 = new SavingsEventDTO();
        assertThat(savingsEventDTO1).isNotEqualTo(savingsEventDTO2);
        savingsEventDTO2.setId(savingsEventDTO1.getId());
        assertThat(savingsEventDTO1).isEqualTo(savingsEventDTO2);
        savingsEventDTO2.setId(2L);
        assertThat(savingsEventDTO1).isNotEqualTo(savingsEventDTO2);
        savingsEventDTO1.setId(null);
        assertThat(savingsEventDTO1).isNotEqualTo(savingsEventDTO2);
    }
}
