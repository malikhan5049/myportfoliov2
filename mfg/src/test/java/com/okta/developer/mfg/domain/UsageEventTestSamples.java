package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class UsageEventTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);
    private static final AtomicInteger intCount = new AtomicInteger(random.nextInt() + 2 * Short.MAX_VALUE);

    public static UsageEvent getUsageEventSample1() {
        return new UsageEvent().id(1L).feature("feature1").costUnits(1);
    }

    public static UsageEvent getUsageEventSample2() {
        return new UsageEvent().id(2L).feature("feature2").costUnits(2);
    }

    public static UsageEvent getUsageEventRandomSampleGenerator() {
        return new UsageEvent().id(longCount.incrementAndGet()).feature(UUID.randomUUID().toString()).costUnits(intCount.incrementAndGet());
    }
}
