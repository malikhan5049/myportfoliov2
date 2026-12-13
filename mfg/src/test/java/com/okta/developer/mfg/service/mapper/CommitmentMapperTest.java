package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.CommitmentAsserts.*;
import static com.okta.developer.mfg.domain.CommitmentTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommitmentMapperTest {

    private CommitmentMapper commitmentMapper;

    @BeforeEach
    void setUp() {
        commitmentMapper = new CommitmentMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getCommitmentSample1();
        var actual = commitmentMapper.toEntity(commitmentMapper.toDto(expected));
        assertCommitmentAllPropertiesEquals(expected, actual);
    }
}
