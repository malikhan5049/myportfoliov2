package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class OfferWindowTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static OfferWindow getOfferWindowSample1() {
        return new OfferWindow().id(1L).daysOfWeek("daysOfWeek1").timezone("timezone1");
    }

    public static OfferWindow getOfferWindowSample2() {
        return new OfferWindow().id(2L).daysOfWeek("daysOfWeek2").timezone("timezone2");
    }

    public static OfferWindow getOfferWindowRandomSampleGenerator() {
        return new OfferWindow()
            .id(longCount.incrementAndGet())
            .daysOfWeek(UUID.randomUUID().toString())
            .timezone(UUID.randomUUID().toString());
    }
}
