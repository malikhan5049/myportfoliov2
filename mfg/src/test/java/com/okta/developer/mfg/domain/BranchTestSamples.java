package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class BranchTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static Branch getBranchSample1() {
        return new Branch().id(1L).addressEn("addressEn1").addressAr("addressAr1").city("city1").placeId("placeId1").hours("hours1");
    }

    public static Branch getBranchSample2() {
        return new Branch().id(2L).addressEn("addressEn2").addressAr("addressAr2").city("city2").placeId("placeId2").hours("hours2");
    }

    public static Branch getBranchRandomSampleGenerator() {
        return new Branch()
            .id(longCount.incrementAndGet())
            .addressEn(UUID.randomUUID().toString())
            .addressAr(UUID.randomUUID().toString())
            .city(UUID.randomUUID().toString())
            .placeId(UUID.randomUUID().toString())
            .hours(UUID.randomUUID().toString());
    }
}
