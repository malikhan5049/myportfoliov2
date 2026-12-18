package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.OfferAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static com.okta.developer.mfg.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import com.okta.developer.mfg.repository.OfferRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.OfferDTO;
import com.okta.developer.mfg.service.mapper.OfferMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for the {@link OfferResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class OfferResourceIT {

    private static final String DEFAULT_OFFER_KEY = "AAAAAAAAAA";
    private static final String UPDATED_OFFER_KEY = "BBBBBBBBBB";

    private static final String DEFAULT_TITLE_EN = "AAAAAAAAAA";
    private static final String UPDATED_TITLE_EN = "BBBBBBBBBB";

    private static final String DEFAULT_TITLE_AR = "AAAAAAAAAA";
    private static final String UPDATED_TITLE_AR = "BBBBBBBBBB";

    private static final String DEFAULT_SUMMARY_EN = "AAAAAAAAAA";
    private static final String UPDATED_SUMMARY_EN = "BBBBBBBBBB";

    private static final String DEFAULT_SUMMARY_AR = "AAAAAAAAAA";
    private static final String UPDATED_SUMMARY_AR = "BBBBBBBBBB";

    private static final OfferChannel DEFAULT_CHANNEL = OfferChannel.IN_STORE;
    private static final OfferChannel UPDATED_CHANNEL = OfferChannel.ONLINE;

    private static final OfferCategory DEFAULT_CATEGORY = OfferCategory.DINING;
    private static final OfferCategory UPDATED_CATEGORY = OfferCategory.ENTERTAINMENT;

    private static final OfferCondition DEFAULT_CONDITION = OfferCondition.NEW;
    private static final OfferCondition UPDATED_CONDITION = OfferCondition.REFURBISHED;

    private static final BigDecimal DEFAULT_PRICE = new BigDecimal(1);
    private static final BigDecimal UPDATED_PRICE = new BigDecimal(2);

    private static final BigDecimal DEFAULT_ORIGINAL_PRICE = new BigDecimal(1);
    private static final BigDecimal UPDATED_ORIGINAL_PRICE = new BigDecimal(2);

    private static final String DEFAULT_CURRENCY = "AAAAAAAAAA";
    private static final String UPDATED_CURRENCY = "BBBBBBBBBB";

    private static final String DEFAULT_EXTERNAL_ID = "AAAAAAAAAA";
    private static final String UPDATED_EXTERNAL_ID = "BBBBBBBBBB";

    private static final OfferStatus DEFAULT_STATUS = OfferStatus.ACTIVE;
    private static final OfferStatus UPDATED_STATUS = OfferStatus.WITHDRAWN;

    private static final SourceTier DEFAULT_SOURCE_TIER = SourceTier.SEED;
    private static final SourceTier UPDATED_SOURCE_TIER = SourceTier.AFFILIATE;

    private static final String DEFAULT_SOURCE_URL = "AAAAAAAAAA";
    private static final String UPDATED_SOURCE_URL = "BBBBBBBBBB";

    private static final Instant DEFAULT_LAST_VERIFIED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_LAST_VERIFIED_AT = Instant.ofEpochMilli(1797131687528L);

    private static final OfferConfidence DEFAULT_CONFIDENCE = OfferConfidence.HIGH;
    private static final OfferConfidence UPDATED_CONFIDENCE = OfferConfidence.MEDIUM;

    private static final String DEFAULT_DEEP_LINK = "AAAAAAAAAA";
    private static final String UPDATED_DEEP_LINK = "BBBBBBBBBB";

    private static final String DEFAULT_FLYER_URL = "AAAAAAAAAA";
    private static final String UPDATED_FLYER_URL = "BBBBBBBBBB";

    private static final Integer DEFAULT_FLYER_PAGES = 1;
    private static final Integer UPDATED_FLYER_PAGES = 2;

    private static final String ENTITY_API_URL = "/api/offers";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private OfferRepository offerRepository;

    @Autowired
    private OfferMapper offerMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private Offer offer;

    private Offer insertedOffer;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Offer createEntity(R2dbcEntityTemplate template) {
        Offer offer = new Offer()
            .offerKey(DEFAULT_OFFER_KEY)
            .titleEn(DEFAULT_TITLE_EN)
            .titleAr(DEFAULT_TITLE_AR)
            .summaryEn(DEFAULT_SUMMARY_EN)
            .summaryAr(DEFAULT_SUMMARY_AR)
            .channel(DEFAULT_CHANNEL)
            .category(DEFAULT_CATEGORY)
            .condition(DEFAULT_CONDITION)
            .price(DEFAULT_PRICE)
            .originalPrice(DEFAULT_ORIGINAL_PRICE)
            .currency(DEFAULT_CURRENCY)
            .externalId(DEFAULT_EXTERNAL_ID)
            .status(DEFAULT_STATUS)
            .sourceTier(DEFAULT_SOURCE_TIER)
            .sourceUrl(DEFAULT_SOURCE_URL)
            .lastVerifiedAt(DEFAULT_LAST_VERIFIED_AT)
            .confidence(DEFAULT_CONFIDENCE)
            .deepLink(DEFAULT_DEEP_LINK)
            .flyerUrl(DEFAULT_FLYER_URL)
            .flyerPages(DEFAULT_FLYER_PAGES);
        // Add required entity
        Merchant merchant;
        merchant = template.insert(MerchantResourceIT.createEntity()).block();
        offer.setMerchant(merchant);
        return offer;
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Offer createUpdatedEntity(R2dbcEntityTemplate template) {
        Offer updatedOffer = new Offer()
            .offerKey(UPDATED_OFFER_KEY)
            .titleEn(UPDATED_TITLE_EN)
            .titleAr(UPDATED_TITLE_AR)
            .summaryEn(UPDATED_SUMMARY_EN)
            .summaryAr(UPDATED_SUMMARY_AR)
            .channel(UPDATED_CHANNEL)
            .category(UPDATED_CATEGORY)
            .condition(UPDATED_CONDITION)
            .price(UPDATED_PRICE)
            .originalPrice(UPDATED_ORIGINAL_PRICE)
            .currency(UPDATED_CURRENCY)
            .externalId(UPDATED_EXTERNAL_ID)
            .status(UPDATED_STATUS)
            .sourceTier(UPDATED_SOURCE_TIER)
            .sourceUrl(UPDATED_SOURCE_URL)
            .lastVerifiedAt(UPDATED_LAST_VERIFIED_AT)
            .confidence(UPDATED_CONFIDENCE)
            .deepLink(UPDATED_DEEP_LINK)
            .flyerUrl(UPDATED_FLYER_URL)
            .flyerPages(UPDATED_FLYER_PAGES);
        // Add required entity
        Merchant merchant;
        merchant = template.insert(MerchantResourceIT.createUpdatedEntity()).block();
        updatedOffer.setMerchant(merchant);
        return updatedOffer;
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(Offer.class).all().block();
        } catch (Exception e) {
            // It can fail, if other entities are still referring this - it will be removed later.
        }
        MerchantResourceIT.deleteEntities(template);
    }

    @BeforeEach
    void setupCsrf() {
        webTestClient = webTestClient.mutateWith(csrf());
    }

    @BeforeEach
    void initTest() {
        offer = createEntity(template);
    }

    @AfterEach
    void cleanup() {
        if (insertedOffer != null) {
            offerRepository.delete(insertedOffer).block();
            insertedOffer = null;
        }
        deleteEntities(template);
    }

    @Test
    void createOffer() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the Offer
        OfferDTO offerDTO = offerMapper.toDto(offer);
        var returnedOfferDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(OfferDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the Offer in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedOffer = offerMapper.toEntity(returnedOfferDTO);
        assertOfferUpdatableFieldsEquals(returnedOffer, getPersistedOffer(returnedOffer));

        insertedOffer = returnedOffer;
    }

    @Test
    void createOfferWithExistingId() throws Exception {
        // Create the Offer with an existing ID
        offer.setId(1L);
        OfferDTO offerDTO = offerMapper.toDto(offer);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkOfferKeyIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setOfferKey(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkTitleEnIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setTitleEn(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkChannelIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setChannel(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkCategoryIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setCategory(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkStatusIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setStatus(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkSourceTierIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setSourceTier(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkSourceUrlIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setSourceUrl(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkLastVerifiedAtIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        offer.setLastVerifiedAt(null);

        // Create the Offer, which fails.
        OfferDTO offerDTO = offerMapper.toDto(offer);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllOffers() {
        // Initialize the database
        insertedOffer = offerRepository.save(offer).block();

        // Get all the offerList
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
            .value(hasItem(offer.getId().intValue()))
            .jsonPath("$.[*].offerKey")
            .value(hasItem(DEFAULT_OFFER_KEY))
            .jsonPath("$.[*].titleEn")
            .value(hasItem(DEFAULT_TITLE_EN))
            .jsonPath("$.[*].titleAr")
            .value(hasItem(DEFAULT_TITLE_AR))
            .jsonPath("$.[*].summaryEn")
            .value(hasItem(DEFAULT_SUMMARY_EN))
            .jsonPath("$.[*].summaryAr")
            .value(hasItem(DEFAULT_SUMMARY_AR))
            .jsonPath("$.[*].channel")
            .value(hasItem(DEFAULT_CHANNEL.toString()))
            .jsonPath("$.[*].category")
            .value(hasItem(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.[*].condition")
            .value(hasItem(DEFAULT_CONDITION.toString()))
            .jsonPath("$.[*].price")
            .value(hasItem(sameNumber(DEFAULT_PRICE)))
            .jsonPath("$.[*].originalPrice")
            .value(hasItem(sameNumber(DEFAULT_ORIGINAL_PRICE)))
            .jsonPath("$.[*].currency")
            .value(hasItem(DEFAULT_CURRENCY))
            .jsonPath("$.[*].externalId")
            .value(hasItem(DEFAULT_EXTERNAL_ID))
            .jsonPath("$.[*].status")
            .value(hasItem(DEFAULT_STATUS.toString()))
            .jsonPath("$.[*].sourceTier")
            .value(hasItem(DEFAULT_SOURCE_TIER.toString()))
            .jsonPath("$.[*].sourceUrl")
            .value(hasItem(DEFAULT_SOURCE_URL))
            .jsonPath("$.[*].lastVerifiedAt")
            .value(hasItem(DEFAULT_LAST_VERIFIED_AT.toString()))
            .jsonPath("$.[*].confidence")
            .value(hasItem(DEFAULT_CONFIDENCE.toString()))
            .jsonPath("$.[*].deepLink")
            .value(hasItem(DEFAULT_DEEP_LINK))
            .jsonPath("$.[*].flyerUrl")
            .value(hasItem(DEFAULT_FLYER_URL))
            .jsonPath("$.[*].flyerPages")
            .value(hasItem(DEFAULT_FLYER_PAGES));
    }

    @Test
    void getOffer() {
        // Initialize the database
        insertedOffer = offerRepository.save(offer).block();

        // Get the offer
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, offer.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(offer.getId().intValue()))
            .jsonPath("$.offerKey")
            .value(is(DEFAULT_OFFER_KEY))
            .jsonPath("$.titleEn")
            .value(is(DEFAULT_TITLE_EN))
            .jsonPath("$.titleAr")
            .value(is(DEFAULT_TITLE_AR))
            .jsonPath("$.summaryEn")
            .value(is(DEFAULT_SUMMARY_EN))
            .jsonPath("$.summaryAr")
            .value(is(DEFAULT_SUMMARY_AR))
            .jsonPath("$.channel")
            .value(is(DEFAULT_CHANNEL.toString()))
            .jsonPath("$.category")
            .value(is(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.condition")
            .value(is(DEFAULT_CONDITION.toString()))
            .jsonPath("$.price")
            .value(is(sameNumber(DEFAULT_PRICE)))
            .jsonPath("$.originalPrice")
            .value(is(sameNumber(DEFAULT_ORIGINAL_PRICE)))
            .jsonPath("$.currency")
            .value(is(DEFAULT_CURRENCY))
            .jsonPath("$.externalId")
            .value(is(DEFAULT_EXTERNAL_ID))
            .jsonPath("$.status")
            .value(is(DEFAULT_STATUS.toString()))
            .jsonPath("$.sourceTier")
            .value(is(DEFAULT_SOURCE_TIER.toString()))
            .jsonPath("$.sourceUrl")
            .value(is(DEFAULT_SOURCE_URL))
            .jsonPath("$.lastVerifiedAt")
            .value(is(DEFAULT_LAST_VERIFIED_AT.toString()))
            .jsonPath("$.confidence")
            .value(is(DEFAULT_CONFIDENCE.toString()))
            .jsonPath("$.deepLink")
            .value(is(DEFAULT_DEEP_LINK))
            .jsonPath("$.flyerUrl")
            .value(is(DEFAULT_FLYER_URL))
            .jsonPath("$.flyerPages")
            .value(is(DEFAULT_FLYER_PAGES));
    }

    @Test
    void getNonExistingOffer() {
        // Get the offer
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingOffer() throws Exception {
        // Initialize the database
        insertedOffer = offerRepository.save(offer).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the offer
        Offer updatedOffer = offerRepository.findById(offer.getId()).block();
        updatedOffer
            .offerKey(UPDATED_OFFER_KEY)
            .titleEn(UPDATED_TITLE_EN)
            .titleAr(UPDATED_TITLE_AR)
            .summaryEn(UPDATED_SUMMARY_EN)
            .summaryAr(UPDATED_SUMMARY_AR)
            .channel(UPDATED_CHANNEL)
            .category(UPDATED_CATEGORY)
            .condition(UPDATED_CONDITION)
            .price(UPDATED_PRICE)
            .originalPrice(UPDATED_ORIGINAL_PRICE)
            .currency(UPDATED_CURRENCY)
            .externalId(UPDATED_EXTERNAL_ID)
            .status(UPDATED_STATUS)
            .sourceTier(UPDATED_SOURCE_TIER)
            .sourceUrl(UPDATED_SOURCE_URL)
            .lastVerifiedAt(UPDATED_LAST_VERIFIED_AT)
            .confidence(UPDATED_CONFIDENCE)
            .deepLink(UPDATED_DEEP_LINK)
            .flyerUrl(UPDATED_FLYER_URL)
            .flyerPages(UPDATED_FLYER_PAGES);
        OfferDTO offerDTO = offerMapper.toDto(updatedOffer);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, offerDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedOfferToMatchAllProperties(updatedOffer);
    }

    @Test
    void putNonExistingOffer() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offer.setId(longCount.incrementAndGet());

        // Create the Offer
        OfferDTO offerDTO = offerMapper.toDto(offer);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, offerDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchOffer() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offer.setId(longCount.incrementAndGet());

        // Create the Offer
        OfferDTO offerDTO = offerMapper.toDto(offer);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamOffer() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offer.setId(longCount.incrementAndGet());

        // Create the Offer
        OfferDTO offerDTO = offerMapper.toDto(offer);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateOfferWithPatch() throws Exception {
        // Initialize the database
        insertedOffer = offerRepository.save(offer).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the offer using partial update
        Offer partialUpdatedOffer = new Offer();
        partialUpdatedOffer.setId(offer.getId());

        partialUpdatedOffer
            .offerKey(UPDATED_OFFER_KEY)
            .titleEn(UPDATED_TITLE_EN)
            .summaryEn(UPDATED_SUMMARY_EN)
            .channel(UPDATED_CHANNEL)
            .category(UPDATED_CATEGORY)
            .price(UPDATED_PRICE)
            .originalPrice(UPDATED_ORIGINAL_PRICE)
            .externalId(UPDATED_EXTERNAL_ID)
            .lastVerifiedAt(UPDATED_LAST_VERIFIED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedOffer.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedOffer))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Offer in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertOfferUpdatableFieldsEquals(createUpdateProxyForBean(partialUpdatedOffer, offer), getPersistedOffer(offer));
    }

    @Test
    void fullUpdateOfferWithPatch() throws Exception {
        // Initialize the database
        insertedOffer = offerRepository.save(offer).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the offer using partial update
        Offer partialUpdatedOffer = new Offer();
        partialUpdatedOffer.setId(offer.getId());

        partialUpdatedOffer
            .offerKey(UPDATED_OFFER_KEY)
            .titleEn(UPDATED_TITLE_EN)
            .titleAr(UPDATED_TITLE_AR)
            .summaryEn(UPDATED_SUMMARY_EN)
            .summaryAr(UPDATED_SUMMARY_AR)
            .channel(UPDATED_CHANNEL)
            .category(UPDATED_CATEGORY)
            .condition(UPDATED_CONDITION)
            .price(UPDATED_PRICE)
            .originalPrice(UPDATED_ORIGINAL_PRICE)
            .currency(UPDATED_CURRENCY)
            .externalId(UPDATED_EXTERNAL_ID)
            .status(UPDATED_STATUS)
            .sourceTier(UPDATED_SOURCE_TIER)
            .sourceUrl(UPDATED_SOURCE_URL)
            .lastVerifiedAt(UPDATED_LAST_VERIFIED_AT)
            .confidence(UPDATED_CONFIDENCE)
            .deepLink(UPDATED_DEEP_LINK)
            .flyerUrl(UPDATED_FLYER_URL)
            .flyerPages(UPDATED_FLYER_PAGES);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedOffer.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedOffer))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Offer in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertOfferUpdatableFieldsEquals(partialUpdatedOffer, getPersistedOffer(partialUpdatedOffer));
    }

    @Test
    void patchNonExistingOffer() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offer.setId(longCount.incrementAndGet());

        // Create the Offer
        OfferDTO offerDTO = offerMapper.toDto(offer);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, offerDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchOffer() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offer.setId(longCount.incrementAndGet());

        // Create the Offer
        OfferDTO offerDTO = offerMapper.toDto(offer);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamOffer() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offer.setId(longCount.incrementAndGet());

        // Create the Offer
        OfferDTO offerDTO = offerMapper.toDto(offer);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(offerDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Offer in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteOffer() {
        // Initialize the database
        insertedOffer = offerRepository.save(offer).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the offer
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, offer.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return offerRepository.count().block();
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

    protected Offer getPersistedOffer(Offer offer) {
        return offerRepository.findById(offer.getId()).block();
    }

    protected void assertPersistedOfferToMatchAllProperties(Offer expectedOffer) {
        // Test fails because reactive api returns an empty object instead of null
        // assertOfferAllPropertiesEquals(expectedOffer, getPersistedOffer(expectedOffer));
        assertOfferUpdatableFieldsEquals(expectedOffer, getPersistedOffer(expectedOffer));
    }

    protected void assertPersistedOfferToMatchUpdatableProperties(Offer expectedOffer) {
        // Test fails because reactive api returns an empty object instead of null
        // assertOfferAllUpdatablePropertiesEquals(expectedOffer, getPersistedOffer(expectedOffer));
        assertOfferUpdatableFieldsEquals(expectedOffer, getPersistedOffer(expectedOffer));
    }
}
