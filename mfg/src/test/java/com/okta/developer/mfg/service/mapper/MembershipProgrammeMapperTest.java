package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.MembershipProgrammeAsserts.*;
import static com.okta.developer.mfg.domain.MembershipProgrammeTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MembershipProgrammeMapperTest {

    private MembershipProgrammeMapper membershipProgrammeMapper;

    @BeforeEach
    void setUp() {
        membershipProgrammeMapper = new MembershipProgrammeMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getMembershipProgrammeSample1();
        var actual = membershipProgrammeMapper.toEntity(membershipProgrammeMapper.toDto(expected));
        assertMembershipProgrammeAllPropertiesEquals(expected, actual);
    }
}
