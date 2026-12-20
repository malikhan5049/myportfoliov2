package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.CommitmentItemAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static com.okta.developer.mfg.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.Commitment;
import com.okta.developer.mfg.domain.CommitmentItem;
import com.okta.developer.mfg.repository.CommitmentItemRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.CommitmentItemDTO;
import com.okta.developer.mfg.service.mapper.CommitmentItemMapper;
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
 * Integration tests for the {@link CommitmentItemResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class CommitmentItemResourceIT {

    private static final BigDecimal DEFAULT_PLANNED_AMOUNT = new BigDecimal(1);
    private static final BigDecimal UPDATED_PLANNED_AMOUNT = new BigDecimal(2);

    private static final String DEFAULT_OUTCOME = "AAAAAAAAAA";
    private static final String UPDATED_OUTCOME = "BBBBBBBBBB";

    private static final Instant DEFAULT_RESOLVED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_RESOLVED_AT = Instant.ofEpochMilli(1797131687528L);

    private static final String ENTITY_API_URL = "/api/commitment-items";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private CommitmentItemRepository commitmentItemRepository;

    @Autowired
    private CommitmentItemMapper commitmentItemMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private CommitmentItem commitmentItem;

    private CommitmentItem insertedCommitmentItem;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static CommitmentItem createEntity(R2dbcEntityTemplate template) {
        CommitmentItem commitmentItem = new CommitmentItem()
            .plannedAmount(DEFAULT_PLANNED_AMOUNT)
            .outcome(DEFAULT_OUTCOME)
            .resolvedAt(DEFAULT_RESOLVED_AT);
        // Add required entity
        Commitment commitment;
        commitment = template.insert(CommitmentResourceIT.createEntity()).block();
        commitmentItem.setCommitment(commitment);
        return commitmentItem;
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static CommitmentItem createUpdatedEntity(R2dbcEntityTemplate template) {
        CommitmentItem updatedCommitmentItem = new CommitmentItem()
            .plannedAmount(UPDATED_PLANNED_AMOUNT)
            .outcome(UPDATED_OUTCOME)
            .resolvedAt(UPDATED_RESOLVED_AT);
        // Add required entity
        Commitment commitment;
        commitment = template.insert(CommitmentResourceIT.createUpdatedEntity()).block();
        updatedCommitmentItem.setCommitment(commitment);
        return updatedCommitmentItem;
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(CommitmentItem.class).all().block();
        } catch (Exception e) {
            // It can fail, if other entities are still referring this - it will be removed later.
        }
        CommitmentResourceIT.deleteEntities(template);
    }

    @BeforeEach
    void setupCsrf() {
        webTestClient = webTestClient.mutateWith(csrf());
    }

    @BeforeEach
    void initTest() {
        commitmentItem = createEntity(template);
    }

    @AfterEach
    void cleanup() {
        if (insertedCommitmentItem != null) {
            commitmentItemRepository.delete(insertedCommitmentItem).block();
            insertedCommitmentItem = null;
        }
        deleteEntities(template);
    }

    @Test
    void createCommitmentItem() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the CommitmentItem
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);
        var returnedCommitmentItemDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(CommitmentItemDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the CommitmentItem in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedCommitmentItem = commitmentItemMapper.toEntity(returnedCommitmentItemDTO);
        assertCommitmentItemUpdatableFieldsEquals(returnedCommitmentItem, getPersistedCommitmentItem(returnedCommitmentItem));

        insertedCommitmentItem = returnedCommitmentItem;
    }

    @Test
    void createCommitmentItemWithExistingId() throws Exception {
        // Create the CommitmentItem with an existing ID
        commitmentItem.setId(1L);
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void getAllCommitmentItems() {
        // Initialize the database
        insertedCommitmentItem = commitmentItemRepository.save(commitmentItem).block();

        // Get all the commitmentItemList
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
            .value(hasItem(commitmentItem.getId().intValue()))
            .jsonPath("$.[*].plannedAmount")
            .value(hasItem(sameNumber(DEFAULT_PLANNED_AMOUNT)))
            .jsonPath("$.[*].outcome")
            .value(hasItem(DEFAULT_OUTCOME))
            .jsonPath("$.[*].resolvedAt")
            .value(hasItem(DEFAULT_RESOLVED_AT.toString()));
    }

    @Test
    void getCommitmentItem() {
        // Initialize the database
        insertedCommitmentItem = commitmentItemRepository.save(commitmentItem).block();

        // Get the commitmentItem
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, commitmentItem.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(commitmentItem.getId().intValue()))
            .jsonPath("$.plannedAmount")
            .value(is(sameNumber(DEFAULT_PLANNED_AMOUNT)))
            .jsonPath("$.outcome")
            .value(is(DEFAULT_OUTCOME))
            .jsonPath("$.resolvedAt")
            .value(is(DEFAULT_RESOLVED_AT.toString()));
    }

    @Test
    void getNonExistingCommitmentItem() {
        // Get the commitmentItem
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingCommitmentItem() throws Exception {
        // Initialize the database
        insertedCommitmentItem = commitmentItemRepository.save(commitmentItem).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the commitmentItem
        CommitmentItem updatedCommitmentItem = commitmentItemRepository.findById(commitmentItem.getId()).block();
        updatedCommitmentItem.plannedAmount(UPDATED_PLANNED_AMOUNT).outcome(UPDATED_OUTCOME).resolvedAt(UPDATED_RESOLVED_AT);
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(updatedCommitmentItem);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, commitmentItemDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedCommitmentItemToMatchAllProperties(updatedCommitmentItem);
    }

    @Test
    void putNonExistingCommitmentItem() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitmentItem.setId(longCount.incrementAndGet());

        // Create the CommitmentItem
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, commitmentItemDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchCommitmentItem() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitmentItem.setId(longCount.incrementAndGet());

        // Create the CommitmentItem
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamCommitmentItem() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitmentItem.setId(longCount.incrementAndGet());

        // Create the CommitmentItem
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateCommitmentItemWithPatch() throws Exception {
        // Initialize the database
        insertedCommitmentItem = commitmentItemRepository.save(commitmentItem).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the commitmentItem using partial update
        CommitmentItem partialUpdatedCommitmentItem = new CommitmentItem();
        partialUpdatedCommitmentItem.setId(commitmentItem.getId());

        partialUpdatedCommitmentItem.plannedAmount(UPDATED_PLANNED_AMOUNT).outcome(UPDATED_OUTCOME);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedCommitmentItem.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedCommitmentItem))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the CommitmentItem in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertCommitmentItemUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedCommitmentItem, commitmentItem),
            getPersistedCommitmentItem(commitmentItem)
        );
    }

    @Test
    void fullUpdateCommitmentItemWithPatch() throws Exception {
        // Initialize the database
        insertedCommitmentItem = commitmentItemRepository.save(commitmentItem).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the commitmentItem using partial update
        CommitmentItem partialUpdatedCommitmentItem = new CommitmentItem();
        partialUpdatedCommitmentItem.setId(commitmentItem.getId());

        partialUpdatedCommitmentItem.plannedAmount(UPDATED_PLANNED_AMOUNT).outcome(UPDATED_OUTCOME).resolvedAt(UPDATED_RESOLVED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedCommitmentItem.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedCommitmentItem))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the CommitmentItem in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertCommitmentItemUpdatableFieldsEquals(partialUpdatedCommitmentItem, getPersistedCommitmentItem(partialUpdatedCommitmentItem));
    }

    @Test
    void patchNonExistingCommitmentItem() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitmentItem.setId(longCount.incrementAndGet());

        // Create the CommitmentItem
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, commitmentItemDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchCommitmentItem() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitmentItem.setId(longCount.incrementAndGet());

        // Create the CommitmentItem
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamCommitmentItem() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        commitmentItem.setId(longCount.incrementAndGet());

        // Create the CommitmentItem
        CommitmentItemDTO commitmentItemDTO = commitmentItemMapper.toDto(commitmentItem);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(commitmentItemDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the CommitmentItem in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteCommitmentItem() {
        // Initialize the database
        insertedCommitmentItem = commitmentItemRepository.save(commitmentItem).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the commitmentItem
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, commitmentItem.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return commitmentItemRepository.count().block();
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

    protected CommitmentItem getPersistedCommitmentItem(CommitmentItem commitmentItem) {
        return commitmentItemRepository.findById(commitmentItem.getId()).block();
    }

    protected void assertPersistedCommitmentItemToMatchAllProperties(CommitmentItem expectedCommitmentItem) {
        // Test fails because reactive api returns an empty object instead of null
        // assertCommitmentItemAllPropertiesEquals(expectedCommitmentItem, getPersistedCommitmentItem(expectedCommitmentItem));
        assertCommitmentItemUpdatableFieldsEquals(expectedCommitmentItem, getPersistedCommitmentItem(expectedCommitmentItem));
    }

    protected void assertPersistedCommitmentItemToMatchUpdatableProperties(CommitmentItem expectedCommitmentItem) {
        // Test fails because reactive api returns an empty object instead of null
        // assertCommitmentItemAllUpdatablePropertiesEquals(expectedCommitmentItem, getPersistedCommitmentItem(expectedCommitmentItem));
        assertCommitmentItemUpdatableFieldsEquals(expectedCommitmentItem, getPersistedCommitmentItem(expectedCommitmentItem));
    }
}
