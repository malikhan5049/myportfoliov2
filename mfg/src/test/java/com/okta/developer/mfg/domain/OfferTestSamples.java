package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class OfferTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);
    private static final AtomicInteger intCount = new AtomicInteger(random.nextInt() + 2 * Short.MAX_VALUE);

    public static Offer getOfferSample1() {
        return new Offer()
            .id(1L)
            .offerKey("offerKey1")
            .titleEn("titleEn1")
            .titleAr("titleAr1")
            .summaryEn("summaryEn1")
            .summaryAr("summaryAr1")
            .currency("currency1")
            .externalId("externalId1")
            .sourceUrl("sourceUrl1")
            .deepLink("deepLink1")
            .flyerUrl("flyerUrl1")
            .flyerPages(1);
    }

    public static Offer getOfferSample2() {
        return new Offer()
            .id(2L)
            .offerKey("offerKey2")
            .titleEn("titleEn2")
            .titleAr("titleAr2")
            .summaryEn("summaryEn2")
            .summaryAr("summaryAr2")
            .currency("currency2")
            .externalId("externalId2")
            .sourceUrl("sourceUrl2")
            .deepLink("deepLink2")
            .flyerUrl("flyerUrl2")
            .flyerPages(2);
    }

    public static Offer getOfferRandomSampleGenerator() {
        return new Offer()
            .id(longCount.incrementAndGet())
            .offerKey(UUID.randomUUID().toString())
            .titleEn(UUID.randomUUID().toString())
            .titleAr(UUID.randomUUID().toString())
            .summaryEn(UUID.randomUUID().toString())
            .summaryAr(UUID.randomUUID().toString())
            .currency(UUID.randomUUID().toString())
            .externalId(UUID.randomUUID().toString())
            .sourceUrl(UUID.randomUUID().toString())
            .deepLink(UUID.randomUUID().toString())
            .flyerUrl(UUID.randomUUID().toString())
            .flyerPages(intCount.incrementAndGet());
    }
}
