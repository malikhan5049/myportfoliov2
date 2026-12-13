package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class UserCardTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static UserCard getUserCardSample1() {
        return new UserCard().id(1L).userKey("userKey1").label("label1");
    }

    public static UserCard getUserCardSample2() {
        return new UserCard().id(2L).userKey("userKey2").label("label2");
    }

    public static UserCard getUserCardRandomSampleGenerator() {
        return new UserCard().id(longCount.incrementAndGet()).userKey(UUID.randomUUID().toString()).label(UUID.randomUUID().toString());
    }
}
