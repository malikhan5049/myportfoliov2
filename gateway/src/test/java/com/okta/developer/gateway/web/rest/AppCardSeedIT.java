package com.okta.developer.gateway.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.gateway.IntegrationTest;
import com.okta.developer.gateway.domain.AppCard;
import com.okta.developer.gateway.repository.AppCardRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Asserts the internal service cards seeded by the Liquibase data changelog.
 */
@IntegrationTest
class AppCardSeedIT {

    @Autowired
    private AppCardRepository appCardRepository;

    private List<AppCard> cardsWithServiceKey(String serviceKey) {
        return appCardRepository.findAll().filter(card -> serviceKey.equals(card.getServiceKey())).collectList().block();
    }

    @Test
    void seededBlogCardMatchesTheCatalogSeed() {
        List<AppCard> cards = cardsWithServiceKey("blog");

        assertThat(cards).hasSize(1);
        AppCard blog = cards.getFirst();
        assertThat(blog.getId()).isEqualTo(1L);
        assertThat(blog.getTitle()).isEqualTo("Blog");
        assertThat(blog.getDescription()).isEqualTo("Central blog with posts and tags for the portfolio.");
        assertThat(blog.getClassification()).isEqualTo("Platform");
        assertThat(blog.getTags()).isEqualTo("blog,posts,tags");
        assertThat(blog.getInternal()).isTrue();
        assertThat(blog.getDeveloperName()).isEqualTo("Portfolio Team");
        assertThat(blog.getTargetUrl()).isEqualTo("http://localhost:9001");
        assertThat(blog.getAddedDate()).isEqualTo(Instant.parse("2026-11-29T00:00:00Z"));
        assertThat(blog.getSetupMinutes()).isEqualTo(5);
        assertThat(blog.getUpvotes()).isEqualTo(128);
        assertThat(blog.getDownvotes()).isEqualTo(3);
        assertThat(blog.getCommentCount()).isEqualTo(12);
        assertThat(blog.getImpressions()).isEqualTo(1204);
        assertThat(blog.getMenuLinks()).isNull();
        assertThat(blog.getDeveloperAvatarUrl()).isNull();
        assertThat(blog.getCoverImageUrl()).isEqualTo("/content/images/landing-blog-cover.svg");
        assertThat(blog.getRepoUrl()).isNull();
        assertThat(blog.getAppStoreUrl()).isNull();
    }

    @Test
    void seededStoreCardMatchesTheCatalogSeed() {
        List<AppCard> cards = cardsWithServiceKey("store");

        assertThat(cards).hasSize(1);
        AppCard store = cards.getFirst();
        assertThat(store.getId()).isEqualTo(2L);
        assertThat(store.getTitle()).isEqualTo("Store");
        assertThat(store.getDescription()).isEqualTo("Product catalog microservice backed by MongoDB.");
        assertThat(store.getClassification()).isEqualTo("Data");
        assertThat(store.getTags()).isEqualTo("store,products,mongodb");
        assertThat(store.getInternal()).isTrue();
        assertThat(store.getDeveloperName()).isEqualTo("Portfolio Team");
        assertThat(store.getTargetUrl()).isEqualTo("http://localhost:9002");
        assertThat(store.getAddedDate()).isEqualTo(Instant.parse("2026-11-29T00:00:00Z"));
        assertThat(store.getSetupMinutes()).isEqualTo(4);
        assertThat(store.getUpvotes()).isEqualTo(96);
        assertThat(store.getDownvotes()).isEqualTo(2);
        assertThat(store.getCommentCount()).isEqualTo(8);
        assertThat(store.getImpressions()).isEqualTo(887);
        assertThat(store.getMenuLinks()).isNull();
        assertThat(store.getDeveloperAvatarUrl()).isNull();
        assertThat(store.getCoverImageUrl()).isEqualTo("/content/images/landing-store-cover.svg");
        assertThat(store.getRepoUrl()).isNull();
        assertThat(store.getAppStoreUrl()).isNull();
    }
}
