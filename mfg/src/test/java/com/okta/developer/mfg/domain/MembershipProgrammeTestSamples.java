package com.okta.developer.mfg.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class MembershipProgrammeTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static MembershipProgramme getMembershipProgrammeSample1() {
        return new MembershipProgramme().id(1L).name("name1").renewalPeriod("renewalPeriod1").affiliateUrl("affiliateUrl1");
    }

    public static MembershipProgramme getMembershipProgrammeSample2() {
        return new MembershipProgramme().id(2L).name("name2").renewalPeriod("renewalPeriod2").affiliateUrl("affiliateUrl2");
    }

    public static MembershipProgramme getMembershipProgrammeRandomSampleGenerator() {
        return new MembershipProgramme()
            .id(longCount.incrementAndGet())
            .name(UUID.randomUUID().toString())
            .renewalPeriod(UUID.randomUUID().toString())
            .affiliateUrl(UUID.randomUUID().toString());
    }
}
