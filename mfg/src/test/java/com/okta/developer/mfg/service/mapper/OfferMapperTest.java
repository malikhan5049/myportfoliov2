package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.OfferAsserts.*;
import static com.okta.developer.mfg.domain.OfferTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OfferMapperTest {

    private OfferMapper offerMapper;

    @BeforeEach
    void setUp() {
        offerMapper = new OfferMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getOfferSample1();
        var actual = offerMapper.toEntity(offerMapper.toDto(expected));
        assertOfferAllPropertiesEquals(expected, actual);
    }
}
