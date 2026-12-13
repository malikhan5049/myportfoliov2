package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.CommitmentItemAsserts.*;
import static com.okta.developer.mfg.domain.CommitmentItemTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommitmentItemMapperTest {

    private CommitmentItemMapper commitmentItemMapper;

    @BeforeEach
    void setUp() {
        commitmentItemMapper = new CommitmentItemMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getCommitmentItemSample1();
        var actual = commitmentItemMapper.toEntity(commitmentItemMapper.toDto(expected));
        assertCommitmentItemAllPropertiesEquals(expected, actual);
    }
}
