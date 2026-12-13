package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class PreferenceSignalDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(PreferenceSignalDTO.class);
        PreferenceSignalDTO preferenceSignalDTO1 = new PreferenceSignalDTO();
        preferenceSignalDTO1.setId(1L);
        PreferenceSignalDTO preferenceSignalDTO2 = new PreferenceSignalDTO();
        assertThat(preferenceSignalDTO1).isNotEqualTo(preferenceSignalDTO2);
        preferenceSignalDTO2.setId(preferenceSignalDTO1.getId());
        assertThat(preferenceSignalDTO1).isEqualTo(preferenceSignalDTO2);
        preferenceSignalDTO2.setId(2L);
        assertThat(preferenceSignalDTO1).isNotEqualTo(preferenceSignalDTO2);
        preferenceSignalDTO1.setId(null);
        assertThat(preferenceSignalDTO1).isNotEqualTo(preferenceSignalDTO2);
    }
}
