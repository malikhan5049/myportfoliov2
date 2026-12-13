package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.CardProductAsserts.*;
import static com.okta.developer.mfg.domain.CardProductTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CardProductMapperTest {

    private CardProductMapper cardProductMapper;

    @BeforeEach
    void setUp() {
        cardProductMapper = new CardProductMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getCardProductSample1();
        var actual = cardProductMapper.toEntity(cardProductMapper.toDto(expected));
        assertCardProductAllPropertiesEquals(expected, actual);
    }
}
