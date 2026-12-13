package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.UserCardAsserts.*;
import static com.okta.developer.mfg.domain.UserCardTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserCardMapperTest {

    private UserCardMapper userCardMapper;

    @BeforeEach
    void setUp() {
        userCardMapper = new UserCardMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getUserCardSample1();
        var actual = userCardMapper.toEntity(userCardMapper.toDto(expected));
        assertUserCardAllPropertiesEquals(expected, actual);
    }
}
