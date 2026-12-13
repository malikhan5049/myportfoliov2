package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class CommitmentDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(CommitmentDTO.class);
        CommitmentDTO commitmentDTO1 = new CommitmentDTO();
        commitmentDTO1.setId(1L);
        CommitmentDTO commitmentDTO2 = new CommitmentDTO();
        assertThat(commitmentDTO1).isNotEqualTo(commitmentDTO2);
        commitmentDTO2.setId(commitmentDTO1.getId());
        assertThat(commitmentDTO1).isEqualTo(commitmentDTO2);
        commitmentDTO2.setId(2L);
        assertThat(commitmentDTO1).isNotEqualTo(commitmentDTO2);
        commitmentDTO1.setId(null);
        assertThat(commitmentDTO1).isNotEqualTo(commitmentDTO2);
    }
}
