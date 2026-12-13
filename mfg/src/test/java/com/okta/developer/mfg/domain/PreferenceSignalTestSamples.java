package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class PreferenceSignalTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static PreferenceSignal getPreferenceSignalSample1() {
        return new PreferenceSignal().id(1L).userKey("userKey1").attribute("attribute1");
    }

    public static PreferenceSignal getPreferenceSignalSample2() {
        return new PreferenceSignal().id(2L).userKey("userKey2").attribute("attribute2");
    }

    public static PreferenceSignal getPreferenceSignalRandomSampleGenerator() {
        return new PreferenceSignal()
            .id(longCount.incrementAndGet())
            .userKey(UUID.randomUUID().toString())
            .attribute(UUID.randomUUID().toString());
    }
}
