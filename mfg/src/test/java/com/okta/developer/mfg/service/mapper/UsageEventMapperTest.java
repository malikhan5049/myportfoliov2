package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.UsageEventAsserts.*;
import static com.okta.developer.mfg.domain.UsageEventTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UsageEventMapperTest {

    private UsageEventMapper usageEventMapper;

    @BeforeEach
    void setUp() {
        usageEventMapper = new UsageEventMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getUsageEventSample1();
        var actual = usageEventMapper.toEntity(usageEventMapper.toDto(expected));
        assertUsageEventAllPropertiesEquals(expected, actual);
    }
}
