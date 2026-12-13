package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class CardProductTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static CardProduct getCardProductSample1() {
        return new CardProduct()
            .id(1L)
            .issuer("issuer1")
            .name("name1")
            .network("network1")
            .type("type1")
            .tier("tier1")
            .imageUrl("imageUrl1");
    }

    public static CardProduct getCardProductSample2() {
        return new CardProduct()
            .id(2L)
            .issuer("issuer2")
            .name("name2")
            .network("network2")
            .type("type2")
            .tier("tier2")
            .imageUrl("imageUrl2");
    }

    public static CardProduct getCardProductRandomSampleGenerator() {
        return new CardProduct()
            .id(longCount.incrementAndGet())
            .issuer(UUID.randomUUID().toString())
            .name(UUID.randomUUID().toString())
            .network(UUID.randomUUID().toString())
            .type(UUID.randomUUID().toString())
            .tier(UUID.randomUUID().toString())
            .imageUrl(UUID.randomUUID().toString());
    }
}
