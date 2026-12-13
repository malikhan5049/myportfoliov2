package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.PreferenceSignalAsserts.*;
import static com.okta.developer.mfg.domain.PreferenceSignalTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PreferenceSignalMapperTest {

    private PreferenceSignalMapper preferenceSignalMapper;

    @BeforeEach
    void setUp() {
        preferenceSignalMapper = new PreferenceSignalMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getPreferenceSignalSample1();
        var actual = preferenceSignalMapper.toEntity(preferenceSignalMapper.toDto(expected));
        assertPreferenceSignalAllPropertiesEquals(expected, actual);
    }
}
