package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.BudgetEnvelopeAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static com.okta.developer.mfg.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.BudgetEnvelope;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.BudgetEnvelopeRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.BudgetEnvelopeDTO;
import com.okta.developer.mfg.service.mapper.BudgetEnvelopeMapper;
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
 * Integration tests for the {@link BudgetEnvelopeResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class BudgetEnvelopeResourceIT {

    private static final String DEFAULT_USER_KEY = "AAAAAAAAAA";
    private static final String UPDATED_USER_KEY = "BBBBBBBBBB";

    private static final OfferCategory DEFAULT_CATEGORY = OfferCategory.DINING;
    private static final OfferCategory UPDATED_CATEGORY = OfferCategory.ENTERTAINMENT;

    private static final Instant DEFAULT_PERIOD_START = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_PERIOD_START = Instant.ofEpochMilli(1797131687528L);

    private static final Instant DEFAULT_PERIOD_END = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_PERIOD_END = Instant.ofEpochMilli(1797131687528L);

    private static final BigDecimal DEFAULT_AMOUNT = new BigDecimal(1);
    private static final BigDecimal UPDATED_AMOUNT = new BigDecimal(2);

    private static final String ENTITY_API_URL = "/api/budget-envelopes";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private BudgetEnvelopeRepository budgetEnvelopeRepository;

    @Autowired
    private BudgetEnvelopeMapper budgetEnvelopeMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private BudgetEnvelope budgetEnvelope;

    private BudgetEnvelope insertedBudgetEnvelope;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static BudgetEnvelope createEntity() {
        return new BudgetEnvelope()
            .userKey(DEFAULT_USER_KEY)
            .category(DEFAULT_CATEGORY)
            .periodStart(DEFAULT_PERIOD_START)
            .periodEnd(DEFAULT_PERIOD_END)
            .amount(DEFAULT_AMOUNT);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static BudgetEnvelope createUpdatedEntity() {
        return new BudgetEnvelope()
            .userKey(UPDATED_USER_KEY)
            .category(UPDATED_CATEGORY)
            .periodStart(UPDATED_PERIOD_START)
            .periodEnd(UPDATED_PERIOD_END)
            .amount(UPDATED_AMOUNT);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(BudgetEnvelope.class).all().block();
        } catch (Exception e) {
            // It can fail, if other entities are still referring this - it will be removed later.
        }
    }

    @BeforeEach
    void setupCsrf() {
        webTestClient = webTestClient.mutateWith(csrf());
    }

    @BeforeEach
    void initTest() {
        budgetEnvelope = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedBudgetEnvelope != null) {
            budgetEnvelopeRepository.delete(insertedBudgetEnvelope).block();
            insertedBudgetEnvelope = null;
        }
        deleteEntities(template);
    }

    @Test
    void createBudgetEnvelope() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the BudgetEnvelope
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);
        var returnedBudgetEnvelopeDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(BudgetEnvelopeDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the BudgetEnvelope in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedBudgetEnvelope = budgetEnvelopeMapper.toEntity(returnedBudgetEnvelopeDTO);
        assertBudgetEnvelopeUpdatableFieldsEquals(returnedBudgetEnvelope, getPersistedBudgetEnvelope(returnedBudgetEnvelope));

        insertedBudgetEnvelope = returnedBudgetEnvelope;
    }

    @Test
    void createBudgetEnvelopeWithExistingId() throws Exception {
        // Create the BudgetEnvelope with an existing ID
        budgetEnvelope.setId(1L);
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkUserKeyIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        budgetEnvelope.setUserKey(null);

        // Create the BudgetEnvelope, which fails.
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkCategoryIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        budgetEnvelope.setCategory(null);

        // Create the BudgetEnvelope, which fails.
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkPeriodStartIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        budgetEnvelope.setPeriodStart(null);

        // Create the BudgetEnvelope, which fails.
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkPeriodEndIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        budgetEnvelope.setPeriodEnd(null);

        // Create the BudgetEnvelope, which fails.
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkAmountIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        budgetEnvelope.setAmount(null);

        // Create the BudgetEnvelope, which fails.
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllBudgetEnvelopes() {
        // Initialize the database
        insertedBudgetEnvelope = budgetEnvelopeRepository.save(budgetEnvelope).block();

        // Get all the budgetEnvelopeList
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
            .value(hasItem(budgetEnvelope.getId().intValue()))
            .jsonPath("$.[*].userKey")
            .value(hasItem(DEFAULT_USER_KEY))
            .jsonPath("$.[*].category")
            .value(hasItem(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.[*].periodStart")
            .value(hasItem(DEFAULT_PERIOD_START.toString()))
            .jsonPath("$.[*].periodEnd")
            .value(hasItem(DEFAULT_PERIOD_END.toString()))
            .jsonPath("$.[*].amount")
            .value(hasItem(sameNumber(DEFAULT_AMOUNT)));
    }

    @Test
    void getBudgetEnvelope() {
        // Initialize the database
        insertedBudgetEnvelope = budgetEnvelopeRepository.save(budgetEnvelope).block();

        // Get the budgetEnvelope
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, budgetEnvelope.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(budgetEnvelope.getId().intValue()))
            .jsonPath("$.userKey")
            .value(is(DEFAULT_USER_KEY))
            .jsonPath("$.category")
            .value(is(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.periodStart")
            .value(is(DEFAULT_PERIOD_START.toString()))
            .jsonPath("$.periodEnd")
            .value(is(DEFAULT_PERIOD_END.toString()))
            .jsonPath("$.amount")
            .value(is(sameNumber(DEFAULT_AMOUNT)));
    }

    @Test
    void getNonExistingBudgetEnvelope() {
        // Get the budgetEnvelope
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingBudgetEnvelope() throws Exception {
        // Initialize the database
        insertedBudgetEnvelope = budgetEnvelopeRepository.save(budgetEnvelope).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the budgetEnvelope
        BudgetEnvelope updatedBudgetEnvelope = budgetEnvelopeRepository.findById(budgetEnvelope.getId()).block();
        updatedBudgetEnvelope
            .userKey(UPDATED_USER_KEY)
            .category(UPDATED_CATEGORY)
            .periodStart(UPDATED_PERIOD_START)
            .periodEnd(UPDATED_PERIOD_END)
            .amount(UPDATED_AMOUNT);
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(updatedBudgetEnvelope);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, budgetEnvelopeDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedBudgetEnvelopeToMatchAllProperties(updatedBudgetEnvelope);
    }

    @Test
    void putNonExistingBudgetEnvelope() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        budgetEnvelope.setId(longCount.incrementAndGet());

        // Create the BudgetEnvelope
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, budgetEnvelopeDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchBudgetEnvelope() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        budgetEnvelope.setId(longCount.incrementAndGet());

        // Create the BudgetEnvelope
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamBudgetEnvelope() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        budgetEnvelope.setId(longCount.incrementAndGet());

        // Create the BudgetEnvelope
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateBudgetEnvelopeWithPatch() throws Exception {
        // Initialize the database
        insertedBudgetEnvelope = budgetEnvelopeRepository.save(budgetEnvelope).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the budgetEnvelope using partial update
        BudgetEnvelope partialUpdatedBudgetEnvelope = new BudgetEnvelope();
        partialUpdatedBudgetEnvelope.setId(budgetEnvelope.getId());

        partialUpdatedBudgetEnvelope.periodStart(UPDATED_PERIOD_START);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedBudgetEnvelope.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedBudgetEnvelope))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the BudgetEnvelope in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertBudgetEnvelopeUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedBudgetEnvelope, budgetEnvelope),
            getPersistedBudgetEnvelope(budgetEnvelope)
        );
    }

    @Test
    void fullUpdateBudgetEnvelopeWithPatch() throws Exception {
        // Initialize the database
        insertedBudgetEnvelope = budgetEnvelopeRepository.save(budgetEnvelope).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the budgetEnvelope using partial update
        BudgetEnvelope partialUpdatedBudgetEnvelope = new BudgetEnvelope();
        partialUpdatedBudgetEnvelope.setId(budgetEnvelope.getId());

        partialUpdatedBudgetEnvelope
            .userKey(UPDATED_USER_KEY)
            .category(UPDATED_CATEGORY)
            .periodStart(UPDATED_PERIOD_START)
            .periodEnd(UPDATED_PERIOD_END)
            .amount(UPDATED_AMOUNT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedBudgetEnvelope.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedBudgetEnvelope))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the BudgetEnvelope in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertBudgetEnvelopeUpdatableFieldsEquals(partialUpdatedBudgetEnvelope, getPersistedBudgetEnvelope(partialUpdatedBudgetEnvelope));
    }

    @Test
    void patchNonExistingBudgetEnvelope() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        budgetEnvelope.setId(longCount.incrementAndGet());

        // Create the BudgetEnvelope
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, budgetEnvelopeDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchBudgetEnvelope() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        budgetEnvelope.setId(longCount.incrementAndGet());

        // Create the BudgetEnvelope
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamBudgetEnvelope() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        budgetEnvelope.setId(longCount.incrementAndGet());

        // Create the BudgetEnvelope
        BudgetEnvelopeDTO budgetEnvelopeDTO = budgetEnvelopeMapper.toDto(budgetEnvelope);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(budgetEnvelopeDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the BudgetEnvelope in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteBudgetEnvelope() {
        // Initialize the database
        insertedBudgetEnvelope = budgetEnvelopeRepository.save(budgetEnvelope).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the budgetEnvelope
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, budgetEnvelope.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return budgetEnvelopeRepository.count().block();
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

    protected BudgetEnvelope getPersistedBudgetEnvelope(BudgetEnvelope budgetEnvelope) {
        return budgetEnvelopeRepository.findById(budgetEnvelope.getId()).block();
    }

    protected void assertPersistedBudgetEnvelopeToMatchAllProperties(BudgetEnvelope expectedBudgetEnvelope) {
        // Test fails because reactive api returns an empty object instead of null
        // assertBudgetEnvelopeAllPropertiesEquals(expectedBudgetEnvelope, getPersistedBudgetEnvelope(expectedBudgetEnvelope));
        assertBudgetEnvelopeUpdatableFieldsEquals(expectedBudgetEnvelope, getPersistedBudgetEnvelope(expectedBudgetEnvelope));
    }

    protected void assertPersistedBudgetEnvelopeToMatchUpdatableProperties(BudgetEnvelope expectedBudgetEnvelope) {
        // Test fails because reactive api returns an empty object instead of null
        // assertBudgetEnvelopeAllUpdatablePropertiesEquals(expectedBudgetEnvelope, getPersistedBudgetEnvelope(expectedBudgetEnvelope));
        assertBudgetEnvelopeUpdatableFieldsEquals(expectedBudgetEnvelope, getPersistedBudgetEnvelope(expectedBudgetEnvelope));
    }
}
