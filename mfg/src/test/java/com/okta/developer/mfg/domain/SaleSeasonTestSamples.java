package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class SaleSeasonTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static SaleSeason getSaleSeasonSample1() {
        return new SaleSeason().id(1L).key("key1").nameEn("nameEn1").nameAr("nameAr1").region("region1");
    }

    public static SaleSeason getSaleSeasonSample2() {
        return new SaleSeason().id(2L).key("key2").nameEn("nameEn2").nameAr("nameAr2").region("region2");
    }

    public static SaleSeason getSaleSeasonRandomSampleGenerator() {
        return new SaleSeason()
            .id(longCount.incrementAndGet())
            .key(UUID.randomUUID().toString())
            .nameEn(UUID.randomUUID().toString())
            .nameAr(UUID.randomUUID().toString())
            .region(UUID.randomUUID().toString());
    }
}
