package com.okta.developer.gateway.web.rest;

import static com.okta.developer.gateway.domain.AppCardAsserts.*;
import static com.okta.developer.gateway.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.gateway.IntegrationTest;
import com.okta.developer.gateway.domain.AppCard;
import com.okta.developer.gateway.repository.AppCardRepository;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for the {@link AppCardResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = { "ROLE_ADMIN" })
class AppCardResourceIT {

    private static final String DEFAULT_TITLE = "AAAAAAAAAA";
    private static final String UPDATED_TITLE = "BBBBBBBBBB";

    private static final String DEFAULT_DESCRIPTION = "AAAAAAAAAA";
    private static final String UPDATED_DESCRIPTION = "BBBBBBBBBB";

    private static final String DEFAULT_CLASSIFICATION = "AAAAAAAAAA";
    private static final String UPDATED_CLASSIFICATION = "BBBBBBBBBB";

    private static final String DEFAULT_TAGS = "AAAAAAAAAA";
    private static final String UPDATED_TAGS = "BBBBBBBBBB";

    private static final Boolean DEFAULT_INTERNAL = false;
    private static final Boolean UPDATED_INTERNAL = true;

    private static final String DEFAULT_SERVICE_KEY = "AAAAAAAAAA";
    private static final String UPDATED_SERVICE_KEY = "BBBBBBBBBB";

    private static final String DEFAULT_DEVELOPER_NAME = "AAAAAAAAAA";
    private static final String UPDATED_DEVELOPER_NAME = "BBBBBBBBBB";

    private static final String DEFAULT_DEVELOPER_AVATAR_URL = "AAAAAAAAAA";
    private static final String UPDATED_DEVELOPER_AVATAR_URL = "BBBBBBBBBB";

    private static final String DEFAULT_COVER_IMAGE_URL = "AAAAAAAAAA";
    private static final String UPDATED_COVER_IMAGE_URL = "BBBBBBBBBB";

    private static final String DEFAULT_TARGET_URL = "AAAAAAAAAA";
    private static final String UPDATED_TARGET_URL = "BBBBBBBBBB";

    private static final String DEFAULT_REPO_URL = "AAAAAAAAAA";
    private static final String UPDATED_REPO_URL = "BBBBBBBBBB";

    private static final String DEFAULT_APP_STORE_URL = "AAAAAAAAAA";
    private static final String UPDATED_APP_STORE_URL = "BBBBBBBBBB";

    private static final String DEFAULT_MENU_LINKS = "AAAAAAAAAA";
    private static final String UPDATED_MENU_LINKS = "BBBBBBBBBB";

    private static final Instant DEFAULT_ADDED_DATE = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_ADDED_DATE = Instant.ofEpochMilli(1703267314559L);

    private static final Integer DEFAULT_SETUP_MINUTES = 1;
    private static final Integer UPDATED_SETUP_MINUTES = 2;

    private static final Integer DEFAULT_UPVOTES = 1;
    private static final Integer UPDATED_UPVOTES = 2;

    private static final Integer DEFAULT_DOWNVOTES = 1;
    private static final Integer UPDATED_DOWNVOTES = 2;

    private static final Integer DEFAULT_COMMENT_COUNT = 1;
    private static final Integer UPDATED_COMMENT_COUNT = 2;

    private static final Integer DEFAULT_IMPRESSIONS = 1;
    private static final Integer UPDATED_IMPRESSIONS = 2;

    private static final String ENTITY_API_URL = "/api/app-cards";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final List<String> SEEDED_SERVICE_KEYS = List.of("blog", "store", "orders", "payments", "mfg");

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private AppCardRepository appCardRepository;

    @Autowired
    private WebTestClient webTestClient;

    private AppCard appCard;

    private AppCard insertedAppCard;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static AppCard createEntity() {
        return new AppCard()
            .title(DEFAULT_TITLE)
            .description(DEFAULT_DESCRIPTION)
            .classification(DEFAULT_CLASSIFICATION)
            .tags(DEFAULT_TAGS)
            .internal(DEFAULT_INTERNAL)
            .serviceKey(DEFAULT_SERVICE_KEY)
            .developerName(DEFAULT_DEVELOPER_NAME)
            .developerAvatarUrl(DEFAULT_DEVELOPER_AVATAR_URL)
            .coverImageUrl(DEFAULT_COVER_IMAGE_URL)
            .targetUrl(DEFAULT_TARGET_URL)
            .repoUrl(DEFAULT_REPO_URL)
            .appStoreUrl(DEFAULT_APP_STORE_URL)
            .menuLinks(DEFAULT_MENU_LINKS)
            .addedDate(DEFAULT_ADDED_DATE)
            .setupMinutes(DEFAULT_SETUP_MINUTES)
            .upvotes(DEFAULT_UPVOTES)
            .downvotes(DEFAULT_DOWNVOTES)
            .commentCount(DEFAULT_COMMENT_COUNT)
            .impressions(DEFAULT_IMPRESSIONS);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static AppCard createUpdatedEntity() {
        return new AppCard()
            .title(UPDATED_TITLE)
            .description(UPDATED_DESCRIPTION)
            .classification(UPDATED_CLASSIFICATION)
            .tags(UPDATED_TAGS)
            .internal(UPDATED_INTERNAL)
            .serviceKey(UPDATED_SERVICE_KEY)
            .developerName(UPDATED_DEVELOPER_NAME)
            .developerAvatarUrl(UPDATED_DEVELOPER_AVATAR_URL)
            .coverImageUrl(UPDATED_COVER_IMAGE_URL)
            .targetUrl(UPDATED_TARGET_URL)
            .repoUrl(UPDATED_REPO_URL)
            .appStoreUrl(UPDATED_APP_STORE_URL)
            .menuLinks(UPDATED_MENU_LINKS)
            .addedDate(UPDATED_ADDED_DATE)
            .setupMinutes(UPDATED_SETUP_MINUTES)
            .upvotes(UPDATED_UPVOTES)
            .downvotes(UPDATED_DOWNVOTES)
            .commentCount(UPDATED_COMMENT_COUNT)
            .impressions(UPDATED_IMPRESSIONS);
    }

    @BeforeEach
    void setupCsrf() {
        webTestClient = webTestClient.mutateWith(csrf());
    }

    @BeforeEach
    void initTest() {
        appCard = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedAppCard != null) {
            appCardRepository.delete(insertedAppCard).block();
            insertedAppCard = null;
        }
        // Keep the Liquibase-seeded service cards intact so the seed and changelog ITs are order-independent.
        appCardRepository
            .findAll()
            .filter(card -> !SEEDED_SERVICE_KEYS.contains(card.getServiceKey()))
            .flatMap(appCardRepository::delete)
            .then()
            .block();
    }

    @Test
    void createAppCard() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the AppCard
        var returnedAppCard = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(AppCard.class)
            .returnResult()
            .getResponseBody();

        // Validate the AppCard in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        assertAppCardUpdatableFieldsEquals(returnedAppCard, getPersistedAppCard(returnedAppCard));

        insertedAppCard = returnedAppCard;
    }

    @Test
    void createAppCardWithExistingId() throws Exception {
        // Create the AppCard with an existing ID
        appCard.setId(1L);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkTitleIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setTitle(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkDescriptionIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setDescription(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkClassificationIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setClassification(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkInternalIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setInternal(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkTargetUrlIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setTargetUrl(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkAddedDateIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setAddedDate(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkUpvotesIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setUpvotes(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkDownvotesIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setDownvotes(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkCommentCountIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setCommentCount(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkImpressionsIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        appCard.setImpressions(null);

        // Create the AppCard, which fails.

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllAppCards() {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();

        // Get all the appCardList
        webTestClient
            .get()
            .uri(ENTITY_API_URL + "?sort=id,desc")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.[*].id")
            .value(hasItem(appCard.getId().intValue()))
            .jsonPath("$.[*].title")
            .value(hasItem(DEFAULT_TITLE))
            .jsonPath("$.[*].description")
            .value(hasItem(DEFAULT_DESCRIPTION))
            .jsonPath("$.[*].classification")
            .value(hasItem(DEFAULT_CLASSIFICATION))
            .jsonPath("$.[*].tags")
            .value(hasItem(DEFAULT_TAGS))
            .jsonPath("$.[*].internal")
            .value(hasItem(DEFAULT_INTERNAL))
            .jsonPath("$.[*].serviceKey")
            .value(hasItem(DEFAULT_SERVICE_KEY))
            .jsonPath("$.[*].developerName")
            .value(hasItem(DEFAULT_DEVELOPER_NAME))
            .jsonPath("$.[*].developerAvatarUrl")
            .value(hasItem(DEFAULT_DEVELOPER_AVATAR_URL))
            .jsonPath("$.[*].coverImageUrl")
            .value(hasItem(DEFAULT_COVER_IMAGE_URL))
            .jsonPath("$.[*].targetUrl")
            .value(hasItem(DEFAULT_TARGET_URL))
            .jsonPath("$.[*].repoUrl")
            .value(hasItem(DEFAULT_REPO_URL))
            .jsonPath("$.[*].appStoreUrl")
            .value(hasItem(DEFAULT_APP_STORE_URL))
            .jsonPath("$.[*].menuLinks")
            .value(hasItem(DEFAULT_MENU_LINKS))
            .jsonPath("$.[*].addedDate")
            .value(hasItem(DEFAULT_ADDED_DATE.toString()))
            .jsonPath("$.[*].setupMinutes")
            .value(hasItem(DEFAULT_SETUP_MINUTES))
            .jsonPath("$.[*].upvotes")
            .value(hasItem(DEFAULT_UPVOTES))
            .jsonPath("$.[*].downvotes")
            .value(hasItem(DEFAULT_DOWNVOTES))
            .jsonPath("$.[*].commentCount")
            .value(hasItem(DEFAULT_COMMENT_COUNT))
            .jsonPath("$.[*].impressions")
            .value(hasItem(DEFAULT_IMPRESSIONS));
    }

    @Test
    void getAppCard() {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();

        // Get the appCard
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, appCard.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(appCard.getId().intValue()))
            .jsonPath("$.title")
            .value(is(DEFAULT_TITLE))
            .jsonPath("$.description")
            .value(is(DEFAULT_DESCRIPTION))
            .jsonPath("$.classification")
            .value(is(DEFAULT_CLASSIFICATION))
            .jsonPath("$.tags")
            .value(is(DEFAULT_TAGS))
            .jsonPath("$.internal")
            .value(is(DEFAULT_INTERNAL))
            .jsonPath("$.serviceKey")
            .value(is(DEFAULT_SERVICE_KEY))
            .jsonPath("$.developerName")
            .value(is(DEFAULT_DEVELOPER_NAME))
            .jsonPath("$.developerAvatarUrl")
            .value(is(DEFAULT_DEVELOPER_AVATAR_URL))
            .jsonPath("$.coverImageUrl")
            .value(is(DEFAULT_COVER_IMAGE_URL))
            .jsonPath("$.targetUrl")
            .value(is(DEFAULT_TARGET_URL))
            .jsonPath("$.repoUrl")
            .value(is(DEFAULT_REPO_URL))
            .jsonPath("$.appStoreUrl")
            .value(is(DEFAULT_APP_STORE_URL))
            .jsonPath("$.menuLinks")
            .value(is(DEFAULT_MENU_LINKS))
            .jsonPath("$.addedDate")
            .value(is(DEFAULT_ADDED_DATE.toString()))
            .jsonPath("$.setupMinutes")
            .value(is(DEFAULT_SETUP_MINUTES))
            .jsonPath("$.upvotes")
            .value(is(DEFAULT_UPVOTES))
            .jsonPath("$.downvotes")
            .value(is(DEFAULT_DOWNVOTES))
            .jsonPath("$.commentCount")
            .value(is(DEFAULT_COMMENT_COUNT))
            .jsonPath("$.impressions")
            .value(is(DEFAULT_IMPRESSIONS));
    }

    @Test
    void getNonExistingAppCard() {
        // Get the appCard
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingAppCard() throws Exception {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the appCard
        AppCard updatedAppCard = appCardRepository.findById(appCard.getId()).block();
        updatedAppCard
            .title(UPDATED_TITLE)
            .description(UPDATED_DESCRIPTION)
            .classification(UPDATED_CLASSIFICATION)
            .tags(UPDATED_TAGS)
            .internal(UPDATED_INTERNAL)
            .serviceKey(UPDATED_SERVICE_KEY)
            .developerName(UPDATED_DEVELOPER_NAME)
            .developerAvatarUrl(UPDATED_DEVELOPER_AVATAR_URL)
            .coverImageUrl(UPDATED_COVER_IMAGE_URL)
            .targetUrl(UPDATED_TARGET_URL)
            .repoUrl(UPDATED_REPO_URL)
            .appStoreUrl(UPDATED_APP_STORE_URL)
            .menuLinks(UPDATED_MENU_LINKS)
            .addedDate(UPDATED_ADDED_DATE)
            .setupMinutes(UPDATED_SETUP_MINUTES)
            .upvotes(UPDATED_UPVOTES)
            .downvotes(UPDATED_DOWNVOTES)
            .commentCount(UPDATED_COMMENT_COUNT)
            .impressions(UPDATED_IMPRESSIONS);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, updatedAppCard.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(updatedAppCard))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedAppCardToMatchAllProperties(updatedAppCard);
    }

    @Test
    void putNonExistingAppCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        appCard.setId(longCount.incrementAndGet());

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, appCard.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchAppCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        appCard.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamAppCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        appCard.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateAppCardWithPatch() throws Exception {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the appCard using partial update
        AppCard partialUpdatedAppCard = createEntity();
        partialUpdatedAppCard.setId(appCard.getId());

        partialUpdatedAppCard
            .description(UPDATED_DESCRIPTION)
            .classification(UPDATED_CLASSIFICATION)
            .internal(UPDATED_INTERNAL)
            .developerName(UPDATED_DEVELOPER_NAME)
            .developerAvatarUrl(UPDATED_DEVELOPER_AVATAR_URL)
            .coverImageUrl(UPDATED_COVER_IMAGE_URL)
            .repoUrl(UPDATED_REPO_URL)
            .menuLinks(UPDATED_MENU_LINKS)
            .setupMinutes(UPDATED_SETUP_MINUTES);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedAppCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedAppCard))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the AppCard in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertAppCardUpdatableFieldsEquals(createUpdateProxyForBean(partialUpdatedAppCard, appCard), getPersistedAppCard(appCard));
    }

    private AppCard patchBodyWithCover(String cover) {
        AppCard patch = createEntity();
        patch.setId(appCard.getId());
        patch.setCoverImageUrl(cover);
        return patch;
    }

    @Test
    void partialUpdateAppCardPersistsALargeDataUrlCover() throws Exception {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();
        String cover = "data:image/png;base64," + "A".repeat(1_400_000);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, appCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(patchBodyWithCover(cover)))
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.coverImageUrl")
            .isEqualTo(cover);

        AppCard stored = appCardRepository.findById(appCard.getId()).block();
        assertThat(stored).isNotNull();
        assertThat(stored.getCoverImageUrl()).isEqualTo(cover);
    }

    @Test
    void partialUpdateAppCardRejectsACoverLongerThanTheEntityCap() throws Exception {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();
        String tooLong = "A".repeat(2_000_001);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, appCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(patchBodyWithCover(tooLong)))
            .exchange()
            .expectStatus()
            .isBadRequest();

        AppCard stored = appCardRepository.findById(appCard.getId()).block();
        assertThat(stored).isNotNull();
        assertThat(stored.getCoverImageUrl()).isEqualTo(DEFAULT_COVER_IMAGE_URL);
    }

    @Test
    @WithMockUser(authorities = { "ROLE_USER" })
    void partialUpdateAppCardCoverIsForbiddenForNonAdminUser() throws Exception {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();
        String cover = "data:image/png;base64," + "A".repeat(1_024);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, appCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(patchBodyWithCover(cover)))
            .exchange()
            .expectStatus()
            .isForbidden();

        AppCard stored = appCardRepository.findById(appCard.getId()).block();
        assertThat(stored).isNotNull();
        assertThat(stored.getCoverImageUrl()).isEqualTo(DEFAULT_COVER_IMAGE_URL);
    }

    @Test
    void fullUpdateAppCardWithPatch() throws Exception {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the appCard using partial update
        AppCard partialUpdatedAppCard = new AppCard();
        partialUpdatedAppCard.setId(appCard.getId());

        partialUpdatedAppCard
            .title(UPDATED_TITLE)
            .description(UPDATED_DESCRIPTION)
            .classification(UPDATED_CLASSIFICATION)
            .tags(UPDATED_TAGS)
            .internal(UPDATED_INTERNAL)
            .serviceKey(UPDATED_SERVICE_KEY)
            .developerName(UPDATED_DEVELOPER_NAME)
            .developerAvatarUrl(UPDATED_DEVELOPER_AVATAR_URL)
            .coverImageUrl(UPDATED_COVER_IMAGE_URL)
            .targetUrl(UPDATED_TARGET_URL)
            .repoUrl(UPDATED_REPO_URL)
            .appStoreUrl(UPDATED_APP_STORE_URL)
            .menuLinks(UPDATED_MENU_LINKS)
            .addedDate(UPDATED_ADDED_DATE)
            .setupMinutes(UPDATED_SETUP_MINUTES)
            .upvotes(UPDATED_UPVOTES)
            .downvotes(UPDATED_DOWNVOTES)
            .commentCount(UPDATED_COMMENT_COUNT)
            .impressions(UPDATED_IMPRESSIONS);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedAppCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedAppCard))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the AppCard in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertAppCardUpdatableFieldsEquals(partialUpdatedAppCard, getPersistedAppCard(partialUpdatedAppCard));
    }

    @Test
    void patchNonExistingAppCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        appCard.setId(longCount.incrementAndGet());

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, appCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchAppCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        appCard.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamAppCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        appCard.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(appCard))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the AppCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteAppCard() {
        // Initialize the database
        insertedAppCard = appCardRepository.save(appCard).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the appCard
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, appCard.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return appCardRepository.count().block();
    }

    protected void assertIncrementedRepositoryCount(long countBefore) {
        assertThat(countBefore + 1).isEqualTo(getRepositoryCount());
    }

    protected void assertDecrementedRepositoryCount(long countBefore) {
        assertThat(countBefore - 1).isEqualTo(getRepositoryCount());
    }

    protected void assertSameRepositoryCount(long countBefore) {
        assertThat(countBefore).isEqualTo(getRepositoryCount());
    }

    protected AppCard getPersistedAppCard(AppCard appCard) {
        return appCardRepository.findById(appCard.getId()).block();
    }

    protected void assertPersistedAppCardToMatchAllProperties(AppCard expectedAppCard) {
        // Test fails because reactive api returns an empty object instead of null
        // assertAppCardAllPropertiesEquals(expectedAppCard, getPersistedAppCard(expectedAppCard));
        assertAppCardUpdatableFieldsEquals(expectedAppCard, getPersistedAppCard(expectedAppCard));
    }

    protected void assertPersistedAppCardToMatchUpdatableProperties(AppCard expectedAppCard) {
        // Test fails because reactive api returns an empty object instead of null
        // assertAppCardAllUpdatablePropertiesEquals(expectedAppCard, getPersistedAppCard(expectedAppCard));
        assertAppCardUpdatableFieldsEquals(expectedAppCard, getPersistedAppCard(expectedAppCard));
    }
}
