package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.OfferWindowAsserts.*;
import static com.okta.developer.mfg.domain.OfferWindowTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OfferWindowMapperTest {

    private OfferWindowMapper offerWindowMapper;

    @BeforeEach
    void setUp() {
        offerWindowMapper = new OfferWindowMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getOfferWindowSample1();
        var actual = offerWindowMapper.toEntity(offerWindowMapper.toDto(expected));
        assertOfferWindowAllPropertiesEquals(expected, actual);
    }
}
