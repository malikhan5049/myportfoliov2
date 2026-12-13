package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class CommitmentTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static Commitment getCommitmentSample1() {
        return new Commitment().id(1L).userKey("userKey1").status("status1").city("city1");
    }

    public static Commitment getCommitmentSample2() {
        return new Commitment().id(2L).userKey("userKey2").status("status2").city("city2");
    }

    public static Commitment getCommitmentRandomSampleGenerator() {
        return new Commitment()
            .id(longCount.incrementAndGet())
            .userKey(UUID.randomUUID().toString())
            .status(UUID.randomUUID().toString())
            .city(UUID.randomUUID().toString());
    }
}
