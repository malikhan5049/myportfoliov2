package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class SavingsEventTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static SavingsEvent getSavingsEventSample1() {
        return new SavingsEvent().id(1L).userKey("userKey1").evidenceRef("evidenceRef1");
    }

    public static SavingsEvent getSavingsEventSample2() {
        return new SavingsEvent().id(2L).userKey("userKey2").evidenceRef("evidenceRef2");
    }

    public static SavingsEvent getSavingsEventRandomSampleGenerator() {
        return new SavingsEvent()
            .id(longCount.incrementAndGet())
            .userKey(UUID.randomUUID().toString())
            .evidenceRef(UUID.randomUUID().toString());
    }
}
