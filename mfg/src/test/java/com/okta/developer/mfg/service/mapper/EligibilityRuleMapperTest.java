package com.okta.developer.mfg.service.mapper;

import static com.okta.developer.mfg.domain.EligibilityRuleAsserts.*;
import static com.okta.developer.mfg.domain.EligibilityRuleTestSamples.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EligibilityRuleMapperTest {

    private EligibilityRuleMapper eligibilityRuleMapper;

    @BeforeEach
    void setUp() {
        eligibilityRuleMapper = new EligibilityRuleMapperImpl();
    }

    @Test
    void shouldConvertToDtoAndBack() {
        var expected = getEligibilityRuleSample1();
        var actual = eligibilityRuleMapper.toEntity(eligibilityRuleMapper.toDto(expected));
        assertEligibilityRuleAllPropertiesEquals(expected, actual);
    }
}
