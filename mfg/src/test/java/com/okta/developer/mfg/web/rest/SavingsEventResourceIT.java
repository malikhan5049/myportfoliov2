package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.SavingsEventAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static com.okta.developer.mfg.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.SavingsEvent;
import com.okta.developer.mfg.domain.enumeration.SavingsGrade;
import com.okta.developer.mfg.repository.SavingsEventRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.SavingsEventDTO;
import com.okta.developer.mfg.service.mapper.SavingsEventMapper;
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
 * Integration tests for the {@link SavingsEventResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class SavingsEventResourceIT {

    private static final String DEFAULT_USER_KEY = "AAAAAAAAAA";
    private static final String UPDATED_USER_KEY = "BBBBBBBBBB";

    private static final BigDecimal DEFAULT_AMOUNT = new BigDecimal(1);
    private static final BigDecimal UPDATED_AMOUNT = new BigDecimal(2);

    private static final SavingsGrade DEFAULT_GRADE = SavingsGrade.VERIFIED;
    private static final SavingsGrade UPDATED_GRADE = SavingsGrade.SELF_REPORTED;

    private static final String DEFAULT_EVIDENCE_REF = "AAAAAAAAAA";
    private static final String UPDATED_EVIDENCE_REF = "BBBBBBBBBB";

    private static final Instant DEFAULT_OCCURRED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_OCCURRED_AT = Instant.ofEpochMilli(1797131687528L);

    private static final String ENTITY_API_URL = "/api/savings-events";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private SavingsEventRepository savingsEventRepository;

    @Autowired
    private SavingsEventMapper savingsEventMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private SavingsEvent savingsEvent;

    private SavingsEvent insertedSavingsEvent;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static SavingsEvent createEntity() {
        return new SavingsEvent()
            .userKey(DEFAULT_USER_KEY)
            .amount(DEFAULT_AMOUNT)
            .grade(DEFAULT_GRADE)
            .evidenceRef(DEFAULT_EVIDENCE_REF)
            .occurredAt(DEFAULT_OCCURRED_AT);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static SavingsEvent createUpdatedEntity() {
        return new SavingsEvent()
            .userKey(UPDATED_USER_KEY)
            .amount(UPDATED_AMOUNT)
            .grade(UPDATED_GRADE)
            .evidenceRef(UPDATED_EVIDENCE_REF)
            .occurredAt(UPDATED_OCCURRED_AT);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(SavingsEvent.class).all().block();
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
        savingsEvent = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedSavingsEvent != null) {
            savingsEventRepository.delete(insertedSavingsEvent).block();
            insertedSavingsEvent = null;
        }
        deleteEntities(template);
    }

    @Test
    void createSavingsEvent() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the SavingsEvent
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);
        var returnedSavingsEventDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(SavingsEventDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the SavingsEvent in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedSavingsEvent = savingsEventMapper.toEntity(returnedSavingsEventDTO);
        assertSavingsEventUpdatableFieldsEquals(returnedSavingsEvent, getPersistedSavingsEvent(returnedSavingsEvent));

        insertedSavingsEvent = returnedSavingsEvent;
    }

    @Test
    void createSavingsEventWithExistingId() throws Exception {
        // Create the SavingsEvent with an existing ID
        savingsEvent.setId(1L);
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkUserKeyIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        savingsEvent.setUserKey(null);

        // Create the SavingsEvent, which fails.
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkAmountIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        savingsEvent.setAmount(null);

        // Create the SavingsEvent, which fails.
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkGradeIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        savingsEvent.setGrade(null);

        // Create the SavingsEvent, which fails.
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkOccurredAtIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        savingsEvent.setOccurredAt(null);

        // Create the SavingsEvent, which fails.
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllSavingsEvents() {
        // Initialize the database
        insertedSavingsEvent = savingsEventRepository.save(savingsEvent).block();

        // Get all the savingsEventList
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
            .value(hasItem(savingsEvent.getId().intValue()))
            .jsonPath("$.[*].userKey")
            .value(hasItem(DEFAULT_USER_KEY))
            .jsonPath("$.[*].amount")
            .value(hasItem(sameNumber(DEFAULT_AMOUNT)))
            .jsonPath("$.[*].grade")
            .value(hasItem(DEFAULT_GRADE.toString()))
            .jsonPath("$.[*].evidenceRef")
            .value(hasItem(DEFAULT_EVIDENCE_REF))
            .jsonPath("$.[*].occurredAt")
            .value(hasItem(DEFAULT_OCCURRED_AT.toString()));
    }

    @Test
    void getSavingsEvent() {
        // Initialize the database
        insertedSavingsEvent = savingsEventRepository.save(savingsEvent).block();

        // Get the savingsEvent
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, savingsEvent.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(savingsEvent.getId().intValue()))
            .jsonPath("$.userKey")
            .value(is(DEFAULT_USER_KEY))
            .jsonPath("$.amount")
            .value(is(sameNumber(DEFAULT_AMOUNT)))
            .jsonPath("$.grade")
            .value(is(DEFAULT_GRADE.toString()))
            .jsonPath("$.evidenceRef")
            .value(is(DEFAULT_EVIDENCE_REF))
            .jsonPath("$.occurredAt")
            .value(is(DEFAULT_OCCURRED_AT.toString()));
    }

    @Test
    void getNonExistingSavingsEvent() {
        // Get the savingsEvent
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingSavingsEvent() throws Exception {
        // Initialize the database
        insertedSavingsEvent = savingsEventRepository.save(savingsEvent).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the savingsEvent
        SavingsEvent updatedSavingsEvent = savingsEventRepository.findById(savingsEvent.getId()).block();
        updatedSavingsEvent
            .userKey(UPDATED_USER_KEY)
            .amount(UPDATED_AMOUNT)
            .grade(UPDATED_GRADE)
            .evidenceRef(UPDATED_EVIDENCE_REF)
            .occurredAt(UPDATED_OCCURRED_AT);
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(updatedSavingsEvent);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, savingsEventDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedSavingsEventToMatchAllProperties(updatedSavingsEvent);
    }

    @Test
    void putNonExistingSavingsEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        savingsEvent.setId(longCount.incrementAndGet());

        // Create the SavingsEvent
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, savingsEventDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchSavingsEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        savingsEvent.setId(longCount.incrementAndGet());

        // Create the SavingsEvent
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamSavingsEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        savingsEvent.setId(longCount.incrementAndGet());

        // Create the SavingsEvent
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateSavingsEventWithPatch() throws Exception {
        // Initialize the database
        insertedSavingsEvent = savingsEventRepository.save(savingsEvent).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the savingsEvent using partial update
        SavingsEvent partialUpdatedSavingsEvent = new SavingsEvent();
        partialUpdatedSavingsEvent.setId(savingsEvent.getId());

        partialUpdatedSavingsEvent.occurredAt(UPDATED_OCCURRED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedSavingsEvent.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedSavingsEvent))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the SavingsEvent in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertSavingsEventUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedSavingsEvent, savingsEvent),
            getPersistedSavingsEvent(savingsEvent)
        );
    }

    @Test
    void fullUpdateSavingsEventWithPatch() throws Exception {
        // Initialize the database
        insertedSavingsEvent = savingsEventRepository.save(savingsEvent).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the savingsEvent using partial update
        SavingsEvent partialUpdatedSavingsEvent = new SavingsEvent();
        partialUpdatedSavingsEvent.setId(savingsEvent.getId());

        partialUpdatedSavingsEvent
            .userKey(UPDATED_USER_KEY)
            .amount(UPDATED_AMOUNT)
            .grade(UPDATED_GRADE)
            .evidenceRef(UPDATED_EVIDENCE_REF)
            .occurredAt(UPDATED_OCCURRED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedSavingsEvent.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedSavingsEvent))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the SavingsEvent in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertSavingsEventUpdatableFieldsEquals(partialUpdatedSavingsEvent, getPersistedSavingsEvent(partialUpdatedSavingsEvent));
    }

    @Test
    void patchNonExistingSavingsEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        savingsEvent.setId(longCount.incrementAndGet());

        // Create the SavingsEvent
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, savingsEventDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchSavingsEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        savingsEvent.setId(longCount.incrementAndGet());

        // Create the SavingsEvent
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamSavingsEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        savingsEvent.setId(longCount.incrementAndGet());

        // Create the SavingsEvent
        SavingsEventDTO savingsEventDTO = savingsEventMapper.toDto(savingsEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(savingsEventDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the SavingsEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteSavingsEvent() {
        // Initialize the database
        insertedSavingsEvent = savingsEventRepository.save(savingsEvent).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the savingsEvent
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, savingsEvent.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return savingsEventRepository.count().block();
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

    protected SavingsEvent getPersistedSavingsEvent(SavingsEvent savingsEvent) {
        return savingsEventRepository.findById(savingsEvent.getId()).block();
    }

    protected void assertPersistedSavingsEventToMatchAllProperties(SavingsEvent expectedSavingsEvent) {
        // Test fails because reactive api returns an empty object instead of null
        // assertSavingsEventAllPropertiesEquals(expectedSavingsEvent, getPersistedSavingsEvent(expectedSavingsEvent));
        assertSavingsEventUpdatableFieldsEquals(expectedSavingsEvent, getPersistedSavingsEvent(expectedSavingsEvent));
    }

    protected void assertPersistedSavingsEventToMatchUpdatableProperties(SavingsEvent expectedSavingsEvent) {
        // Test fails because reactive api returns an empty object instead of null
        // assertSavingsEventAllUpdatablePropertiesEquals(expectedSavingsEvent, getPersistedSavingsEvent(expectedSavingsEvent));
        assertSavingsEventUpdatableFieldsEquals(expectedSavingsEvent, getPersistedSavingsEvent(expectedSavingsEvent));
    }
}
