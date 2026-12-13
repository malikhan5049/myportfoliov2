package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class UsageEventDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(UsageEventDTO.class);
        UsageEventDTO usageEventDTO1 = new UsageEventDTO();
        usageEventDTO1.setId(1L);
        UsageEventDTO usageEventDTO2 = new UsageEventDTO();
        assertThat(usageEventDTO1).isNotEqualTo(usageEventDTO2);
        usageEventDTO2.setId(usageEventDTO1.getId());
        assertThat(usageEventDTO1).isEqualTo(usageEventDTO2);
        usageEventDTO2.setId(2L);
        assertThat(usageEventDTO1).isNotEqualTo(usageEventDTO2);
        usageEventDTO1.setId(null);
        assertThat(usageEventDTO1).isNotEqualTo(usageEventDTO2);
    }
}
