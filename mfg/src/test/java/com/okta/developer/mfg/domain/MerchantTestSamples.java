package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class MerchantTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static Merchant getMerchantSample1() {
        return new Merchant()
            .id(1L)
            .nameEn("nameEn1")
            .nameAr("nameAr1")
            .slug("slug1")
            .logo("logo1")
            .website("website1")
            .phone("phone1")
            .appUrl("appUrl1");
    }

    public static Merchant getMerchantSample2() {
        return new Merchant()
            .id(2L)
            .nameEn("nameEn2")
            .nameAr("nameAr2")
            .slug("slug2")
            .logo("logo2")
            .website("website2")
            .phone("phone2")
            .appUrl("appUrl2");
    }

    public static Merchant getMerchantRandomSampleGenerator() {
        return new Merchant()
            .id(longCount.incrementAndGet())
            .nameEn(UUID.randomUUID().toString())
            .nameAr(UUID.randomUUID().toString())
            .slug(UUID.randomUUID().toString())
            .logo(UUID.randomUUID().toString())
            .website(UUID.randomUUID().toString())
            .phone(UUID.randomUUID().toString())
            .appUrl(UUID.randomUUID().toString());
    }
}
