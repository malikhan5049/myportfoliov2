package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.SaleSeasonAsserts.*;
import static com.okta.developer.mfg.domain.SaleSeasonTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SaleSeasonMapperTest {

    private SaleSeasonMapper saleSeasonMapper;

    @BeforeEach
    void setUp() {
        saleSeasonMapper = new SaleSeasonMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getSaleSeasonSample1();
        var actual = saleSeasonMapper.toEntity(saleSeasonMapper.toDto(expected));
        assertSaleSeasonAllPropertiesEquals(expected, actual);
    }
}
