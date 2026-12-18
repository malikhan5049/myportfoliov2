package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.CommitmentAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static com.okta.developer.mfg.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.Commitment;
import com.okta.developer.mfg.domain.enumeration.CommitmentKind;
import com.okta.developer.mfg.repository.CommitmentRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.CommitmentDTO;
import com.okta.developer.mfg.service.mapper.CommitmentMapper;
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
 * Integration tests for the {@link CommitmentResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class CommitmentResourceIT {

    private static final String DEFAULT_USER_KEY = "AAAAAAAAAA";
    private static final String UPDATED_USER_KEY = "BBBBBBBBBB";

    private static final CommitmentKind DEFAULT_KIND = CommitmentKind.PLAN;
    private static final CommitmentKind UPDATED_KIND = CommitmentKind.OCCASION;

    private static final String DEFAULT_STATUS = "AAAAAAAAAA";
    private static final String UPDATED_STATUS = "BBBBBBBBBB";

    private static final Instant DEFAULT_STARTS_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_STARTS_AT = Instant.ofEpochMilli(1797131687528L);

    private static final Instant DEFAULT_DEADLINE = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_DEADLINE = Instant.ofEpochMilli(1797131687528L);

    private static final String DEFAULT_CITY = "AAAAAAAAAA";
    private static final String UPDATED_CITY = "BBBBBBBBBB";

    private static final BigDecimal DEFAULT_BUDGET_AMOUNT = new BigDecimal(1);
    private static final BigDecimal UPDATED_BUDGET_AMOUNT = new BigDecimal(2);

    private static final String ENTITY_API_URL = "/api/commitments";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private CommitmentRepository commitmentRepository;

    @Autowired
    private CommitmentMapper commitmentMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private Commitment commitment;

    private Commitment insertedCommitment;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Commitment createEntity() {
        return new Commitment()
            .userKey(DEFAULT_USER_KEY)
            .kind(DEFAULT_KIND)
            .status(DEFAULT_STATUS)
            .startsAt(DEFAULT_STARTS_AT)
            .deadline(DEFAULT_DEADLINE)
            .city(DEFAULT_CITY)
            .budgetAmount(DEFAULT_BUDGET_AMOUNT);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Commitment createUpdatedEntity() {
        return new Commitment()
            .userKey(UPDATED_USER_KEY)
            .kind(UPDATED_KIND)
            .status(UPDATED_STATUS)
            .startsAt(UPDATED_STARTS_AT)
            .deadline(UPDATED_DEADLINE)
            .city(UPDATED_CITY)
            .budgetAmount(UPDATED_BUDGET_AMOUNT);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(Commitment.class).all().block();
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
        commitment = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedCommitment != null) {
            commitmentRepository.delete(insertedCommitment).block();
            insertedCommitment = null;
        }
        deleteEntities(template);
    }

    @Test
    void createCommitment() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the Commitment
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);
        var returnedCommitmentDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(CommitmentDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the Commitment in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedCommitment = commitmentMapper.toEntity(returnedCommitmentDTO);
        assertCommitmentUpdatableFieldsEquals(returnedCommitment, getPersistedCommitment(returnedCommitment));

        insertedCommitment = returnedCommitment;
    }

    @Test
    void createCommitmentWithExistingId() throws Exception {
        // Create the Commitment with an existing ID
        commitment.setId(1L);
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkUserKeyIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        commitment.setUserKey(null);

        // Create the Commitment, which fails.
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkKindIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        commitment.setKind(null);

        // Create the Commitment, which fails.
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllCommitments() {
        // Initialize the database
        insertedCommitment = commitmentRepository.save(commitment).block();

        // Get all the commitmentList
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
            .value(hasItem(commitment.getId().intValue()))
            .jsonPath("$.[*].userKey")
            .value(hasItem(DEFAULT_USER_KEY))
            .jsonPath("$.[*].kind")
            .value(hasItem(DEFAULT_KIND.toString()))
            .jsonPath("$.[*].status")
            .value(hasItem(DEFAULT_STATUS))
            .jsonPath("$.[*].startsAt")
            .value(hasItem(DEFAULT_STARTS_AT.toString()))
            .jsonPath("$.[*].deadline")
            .value(hasItem(DEFAULT_DEADLINE.toString()))
            .jsonPath("$.[*].city")
            .value(hasItem(DEFAULT_CITY))
            .jsonPath("$.[*].budgetAmount")
            .value(hasItem(sameNumber(DEFAULT_BUDGET_AMOUNT)));
    }

    @Test
    void getCommitment() {
        // Initialize the database
        insertedCommitment = commitmentRepository.save(commitment).block();

        // Get the commitment
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, commitment.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(commitment.getId().intValue()))
            .jsonPath("$.userKey")
            .value(is(DEFAULT_USER_KEY))
            .jsonPath("$.kind")
            .value(is(DEFAULT_KIND.toString()))
            .jsonPath("$.status")
            .value(is(DEFAULT_STATUS))
            .jsonPath("$.startsAt")
            .value(is(DEFAULT_STARTS_AT.toString()))
            .jsonPath("$.deadline")
            .value(is(DEFAULT_DEADLINE.toString()))
            .jsonPath("$.city")
            .value(is(DEFAULT_CITY))
            .jsonPath("$.budgetAmount")
            .value(is(sameNumber(DEFAULT_BUDGET_AMOUNT)));
    }

    @Test
    void getNonExistingCommitment() {
        // Get the commitment
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingCommitment() throws Exception {
        // Initialize the database
        insertedCommitment = commitmentRepository.save(commitment).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the commitment
        Commitment updatedCommitment = commitmentRepository.findById(commitment.getId()).block();
        updatedCommitment
            .userKey(UPDATED_USER_KEY)
            .kind(UPDATED_KIND)
            .status(UPDATED_STATUS)
            .startsAt(UPDATED_STARTS_AT)
            .deadline(UPDATED_DEADLINE)
            .city(UPDATED_CITY)
            .budgetAmount(UPDATED_BUDGET_AMOUNT);
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(updatedCommitment);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, commitmentDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedCommitmentToMatchAllProperties(updatedCommitment);
    }

    @Test
    void putNonExistingCommitment() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitment.setId(longCount.incrementAndGet());

        // Create the Commitment
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, commitmentDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchCommitment() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitment.setId(longCount.incrementAndGet());

        // Create the Commitment
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamCommitment() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitment.setId(longCount.incrementAndGet());

        // Create the Commitment
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateCommitmentWithPatch() throws Exception {
        // Initialize the database
        insertedCommitment = commitmentRepository.save(commitment).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the commitment using partial update
        Commitment partialUpdatedCommitment = new Commitment();
        partialUpdatedCommitment.setId(commitment.getId());

        partialUpdatedCommitment
            .userKey(UPDATED_USER_KEY)
            .kind(UPDATED_KIND)
            .startsAt(UPDATED_STARTS_AT)
            .deadline(UPDATED_DEADLINE)
            .city(UPDATED_CITY)
            .budgetAmount(UPDATED_BUDGET_AMOUNT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedCommitment.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedCommitment))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Commitment in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertCommitmentUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedCommitment, commitment),
            getPersistedCommitment(commitment)
        );
    }

    @Test
    void fullUpdateCommitmentWithPatch() throws Exception {
        // Initialize the database
        insertedCommitment = commitmentRepository.save(commitment).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the commitment using partial update
        Commitment partialUpdatedCommitment = new Commitment();
        partialUpdatedCommitment.setId(commitment.getId());

        partialUpdatedCommitment
            .userKey(UPDATED_USER_KEY)
            .kind(UPDATED_KIND)
            .status(UPDATED_STATUS)
            .startsAt(UPDATED_STARTS_AT)
            .deadline(UPDATED_DEADLINE)
            .city(UPDATED_CITY)
            .budgetAmount(UPDATED_BUDGET_AMOUNT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedCommitment.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedCommitment))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Commitment in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertCommitmentUpdatableFieldsEquals(partialUpdatedCommitment, getPersistedCommitment(partialUpdatedCommitment));
    }

    @Test
    void patchNonExistingCommitment() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitment.setId(longCount.incrementAndGet());

        // Create the Commitment
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, commitmentDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchCommitment() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitment.setId(longCount.incrementAndGet());

        // Create the Commitment
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamCommitment() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitment.setId(longCount.incrementAndGet());

        // Create the Commitment
        CommitmentDTO commitmentDTO = commitmentMapper.toDto(commitment);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(commitmentDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Commitment in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteCommitment() {
        // Initialize the database
        insertedCommitment = commitmentRepository.save(commitment).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the commitment
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, commitment.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return commitmentRepository.count().block();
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

    protected Commitment getPersistedCommitment(Commitment commitment) {
        return commitmentRepository.findById(commitment.getId()).block();
    }

    protected void assertPersistedCommitmentToMatchAllProperties(Commitment expectedCommitment) {
        // Test fails because reactive api returns an empty object instead of null
        // assertCommitmentAllPropertiesEquals(expectedCommitment, getPersistedCommitment(expectedCommitment));
        assertCommitmentUpdatableFieldsEquals(expectedCommitment, getPersistedCommitment(expectedCommitment));
    }

    protected void assertPersistedCommitmentToMatchUpdatableProperties(Commitment expectedCommitment) {
        // Test fails because reactive api returns an empty object instead of null
        // assertCommitmentAllUpdatablePropertiesEquals(expectedCommitment, getPersistedCommitment(expectedCommitment));
        assertCommitmentUpdatableFieldsEquals(expectedCommitment, getPersistedCommitment(expectedCommitment));
    }
}
