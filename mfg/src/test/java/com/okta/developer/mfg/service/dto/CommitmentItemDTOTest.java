package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class CommitmentItemDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(CommitmentItemDTO.class);
        CommitmentItemDTO commitmentItemDTO1 = new CommitmentItemDTO();
        commitmentItemDTO1.setId(1L);
        CommitmentItemDTO commitmentItemDTO2 = new CommitmentItemDTO();
        assertThat(commitmentItemDTO1).isNotEqualTo(commitmentItemDTO2);
        commitmentItemDTO2.setId(commitmentItemDTO1.getId());
        assertThat(commitmentItemDTO1).isEqualTo(commitmentItemDTO2);
        commitmentItemDTO2.setId(2L);
        assertThat(commitmentItemDTO1).isNotEqualTo(commitmentItemDTO2);
        commitmentItemDTO1.setId(null);
        assertThat(commitmentItemDTO1).isNotEqualTo(commitmentItemDTO2);
    }
}
