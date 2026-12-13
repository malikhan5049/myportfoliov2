package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.BudgetEnvelopeAsserts.*;
import static com.okta.developer.mfg.domain.BudgetEnvelopeTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BudgetEnvelopeMapperTest {

    private BudgetEnvelopeMapper budgetEnvelopeMapper;

    @BeforeEach
    void setUp() {
        budgetEnvelopeMapper = new BudgetEnvelopeMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getBudgetEnvelopeSample1();
        var actual = budgetEnvelopeMapper.toEntity(budgetEnvelopeMapper.toDto(expected));
        assertBudgetEnvelopeAllPropertiesEquals(expected, actual);
    }
}
