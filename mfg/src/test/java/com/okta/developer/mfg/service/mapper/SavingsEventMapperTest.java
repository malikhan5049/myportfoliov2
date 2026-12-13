package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.SavingsEventAsserts.*;
import static com.okta.developer.mfg.domain.SavingsEventTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SavingsEventMapperTest {

    private SavingsEventMapper savingsEventMapper;

    @BeforeEach
    void setUp() {
        savingsEventMapper = new SavingsEventMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getSavingsEventSample1();
        var actual = savingsEventMapper.toEntity(savingsEventMapper.toDto(expected));
        assertSavingsEventAllPropertiesEquals(expected, actual);
    }
}
