package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.MerchantAsserts.*;
import static com.okta.developer.mfg.domain.MerchantTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MerchantMapperTest {

    private MerchantMapper merchantMapper;

    @BeforeEach
    void setUp() {
        merchantMapper = new MerchantMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getMerchantSample1();
        var actual = merchantMapper.toEntity(merchantMapper.toDto(expected));
        assertMerchantAllPropertiesEquals(expected, actual);
    }
}
