package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class CommitmentItemTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static CommitmentItem getCommitmentItemSample1() {
        return new CommitmentItem().id(1L).outcome("outcome1");
    }

    public static CommitmentItem getCommitmentItemSample2() {
        return new CommitmentItem().id(2L).outcome("outcome2");
    }

    public static CommitmentItem getCommitmentItemRandomSampleGenerator() {
        return new CommitmentItem().id(longCount.incrementAndGet()).outcome(UUID.randomUUID().toString());
    }
}
