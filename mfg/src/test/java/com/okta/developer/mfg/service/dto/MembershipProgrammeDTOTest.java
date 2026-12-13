package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class MembershipProgrammeDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(MembershipProgrammeDTO.class);
        MembershipProgrammeDTO membershipProgrammeDTO1 = new MembershipProgrammeDTO();
        membershipProgrammeDTO1.setId(1L);
        MembershipProgrammeDTO membershipProgrammeDTO2 = new MembershipProgrammeDTO();
        assertThat(membershipProgrammeDTO1).isNotEqualTo(membershipProgrammeDTO2);
        membershipProgrammeDTO2.setId(membershipProgrammeDTO1.getId());
        assertThat(membershipProgrammeDTO1).isEqualTo(membershipProgrammeDTO2);
        membershipProgrammeDTO2.setId(2L);
        assertThat(membershipProgrammeDTO1).isNotEqualTo(membershipProgrammeDTO2);
        membershipProgrammeDTO1.setId(null);
        assertThat(membershipProgrammeDTO1).isNotEqualTo(membershipProgrammeDTO2);
    }
}
