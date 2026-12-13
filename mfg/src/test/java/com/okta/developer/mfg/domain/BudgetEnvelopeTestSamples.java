package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class BudgetEnvelopeTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static BudgetEnvelope getBudgetEnvelopeSample1() {
        return new BudgetEnvelope().id(1L).userKey("userKey1");
    }

    public static BudgetEnvelope getBudgetEnvelopeSample2() {
        return new BudgetEnvelope().id(2L).userKey("userKey2");
    }

    public static BudgetEnvelope getBudgetEnvelopeRandomSampleGenerator() {
        return new BudgetEnvelope().id(longCount.incrementAndGet()).userKey(UUID.randomUUID().toString());
    }
}
