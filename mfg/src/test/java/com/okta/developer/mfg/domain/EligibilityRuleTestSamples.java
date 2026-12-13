package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class EligibilityRuleTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static EligibilityRule getEligibilityRuleSample1() {
        return new EligibilityRule().id(1L).textEn("textEn1").textAr("textAr1");
    }

    public static EligibilityRule getEligibilityRuleSample2() {
        return new EligibilityRule().id(2L).textEn("textEn2").textAr("textAr2");
    }

    public static EligibilityRule getEligibilityRuleRandomSampleGenerator() {
        return new EligibilityRule()
            .id(longCount.incrementAndGet())
            .textEn(UUID.randomUUID().toString())
            .textAr(UUID.randomUUID().toString());
    }
}
