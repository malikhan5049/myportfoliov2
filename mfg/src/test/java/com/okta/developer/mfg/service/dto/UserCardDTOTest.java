package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class UserCardDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(UserCardDTO.class);
        UserCardDTO userCardDTO1 = new UserCardDTO();
        userCardDTO1.setId(1L);
        UserCardDTO userCardDTO2 = new UserCardDTO();
        assertThat(userCardDTO1).isNotEqualTo(userCardDTO2);
        userCardDTO2.setId(userCardDTO1.getId());
        assertThat(userCardDTO1).isEqualTo(userCardDTO2);
        userCardDTO2.setId(2L);
        assertThat(userCardDTO1).isNotEqualTo(userCardDTO2);
        userCardDTO1.setId(null);
        assertThat(userCardDTO1).isNotEqualTo(userCardDTO2);
    }
}
