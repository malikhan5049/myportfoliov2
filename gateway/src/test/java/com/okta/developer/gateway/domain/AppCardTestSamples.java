package com.okta.developer.gateway.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class AppCardTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);
    private static final AtomicInteger intCount = new AtomicInteger(random.nextInt() + 2 * Short.MAX_VALUE);

    public static AppCard getAppCardSample1() {
        return new AppCard()
            .id(1L)
            .title("title1")
            .description("description1")
            .classification("classification1")
            .tags("tags1")
            .serviceKey("serviceKey1")
            .developerName("developerName1")
            .developerAvatarUrl("developerAvatarUrl1")
            .coverImageUrl("coverImageUrl1")
            .targetUrl("targetUrl1")
            .repoUrl("repoUrl1")
            .appStoreUrl("appStoreUrl1")
            .setupMinutes(1)
            .upvotes(1)
            .downvotes(1)
            .commentCount(1)
            .impressions(1);
    }

    public static AppCard getAppCardSample2() {
        return new AppCard()
            .id(2L)
            .title("title2")
            .description("description2")
            .classification("classification2")
            .tags("tags2")
            .serviceKey("serviceKey2")
            .developerName("developerName2")
            .developerAvatarUrl("developerAvatarUrl2")
            .coverImageUrl("coverImageUrl2")
            .targetUrl("targetUrl2")
            .repoUrl("repoUrl2")
            .appStoreUrl("appStoreUrl2")
            .setupMinutes(2)
            .upvotes(2)
            .downvotes(2)
            .commentCount(2)
            .impressions(2);
    }

    public static AppCard getAppCardRandomSampleGenerator() {
        return new AppCard()
            .id(longCount.incrementAndGet())
            .title(UUID.randomUUID().toString())
            .description(UUID.randomUUID().toString())
            .classification(UUID.randomUUID().toString())
            .tags(UUID.randomUUID().toString())
            .serviceKey(UUID.randomUUID().toString())
            .developerName(UUID.randomUUID().toString())
            .developerAvatarUrl(UUID.randomUUID().toString())
            .coverImageUrl(UUID.randomUUID().toString())
            .targetUrl(UUID.randomUUID().toString())
            .repoUrl(UUID.randomUUID().toString())
            .appStoreUrl(UUID.randomUUID().toString())
            .setupMinutes(intCount.incrementAndGet())
            .upvotes(intCount.incrementAndGet())
            .downvotes(intCount.incrementAndGet())
            .commentCount(intCount.incrementAndGet())
            .impressions(intCount.incrementAndGet());
    }
}
