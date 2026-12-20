package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.UsageEventAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.UsageEvent;
import com.okta.developer.mfg.repository.UsageEventRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.UsageEventDTO;
import com.okta.developer.mfg.service.mapper.UsageEventMapper;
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
 * Integration tests for the {@link UsageEventResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class UsageEventResourceIT {

    private static final String DEFAULT_FEATURE = "AAAAAAAAAA";
    private static final String UPDATED_FEATURE = "BBBBBBBBBB";

    private static final Integer DEFAULT_COST_UNITS = 1;
    private static final Integer UPDATED_COST_UNITS = 2;

    private static final Instant DEFAULT_OCCURRED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_OCCURRED_AT = Instant.ofEpochMilli(1797131687528L);

    private static final String ENTITY_API_URL = "/api/usage-events";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private UsageEventRepository usageEventRepository;

    @Autowired
    private UsageEventMapper usageEventMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private UsageEvent usageEvent;

    private UsageEvent insertedUsageEvent;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static UsageEvent createEntity() {
        return new UsageEvent().feature(DEFAULT_FEATURE).costUnits(DEFAULT_COST_UNITS).occurredAt(DEFAULT_OCCURRED_AT);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static UsageEvent createUpdatedEntity() {
        return new UsageEvent().feature(UPDATED_FEATURE).costUnits(UPDATED_COST_UNITS).occurredAt(UPDATED_OCCURRED_AT);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(UsageEvent.class).all().block();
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
        usageEvent = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedUsageEvent != null) {
            usageEventRepository.delete(insertedUsageEvent).block();
            insertedUsageEvent = null;
        }
        deleteEntities(template);
    }

    @Test
    void createUsageEvent() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the UsageEvent
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);
        var returnedUsageEventDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(UsageEventDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the UsageEvent in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedUsageEvent = usageEventMapper.toEntity(returnedUsageEventDTO);
        assertUsageEventUpdatableFieldsEquals(returnedUsageEvent, getPersistedUsageEvent(returnedUsageEvent));

        insertedUsageEvent = returnedUsageEvent;
    }

    @Test
    void createUsageEventWithExistingId() throws Exception {
        // Create the UsageEvent with an existing ID
        usageEvent.setId(1L);
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkFeatureIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        usageEvent.setFeature(null);

        // Create the UsageEvent, which fails.
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkCostUnitsIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        usageEvent.setCostUnits(null);

        // Create the UsageEvent, which fails.
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkOccurredAtIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        usageEvent.setOccurredAt(null);

        // Create the UsageEvent, which fails.
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllUsageEvents() {
        // Initialize the database
        insertedUsageEvent = usageEventRepository.save(usageEvent).block();

        // Get all the usageEventList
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
            .value(hasItem(usageEvent.getId().intValue()))
            .jsonPath("$.[*].feature")
            .value(hasItem(DEFAULT_FEATURE))
            .jsonPath("$.[*].costUnits")
            .value(hasItem(DEFAULT_COST_UNITS))
            .jsonPath("$.[*].occurredAt")
            .value(hasItem(DEFAULT_OCCURRED_AT.toString()));
    }

    @Test
    void getUsageEvent() {
        // Initialize the database
        insertedUsageEvent = usageEventRepository.save(usageEvent).block();

        // Get the usageEvent
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, usageEvent.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(usageEvent.getId().intValue()))
            .jsonPath("$.feature")
            .value(is(DEFAULT_FEATURE))
            .jsonPath("$.costUnits")
            .value(is(DEFAULT_COST_UNITS))
            .jsonPath("$.occurredAt")
            .value(is(DEFAULT_OCCURRED_AT.toString()));
    }

    @Test
    void getNonExistingUsageEvent() {
        // Get the usageEvent
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingUsageEvent() throws Exception {
        // Initialize the database
        insertedUsageEvent = usageEventRepository.save(usageEvent).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the usageEvent
        UsageEvent updatedUsageEvent = usageEventRepository.findById(usageEvent.getId()).block();
        updatedUsageEvent.feature(UPDATED_FEATURE).costUnits(UPDATED_COST_UNITS).occurredAt(UPDATED_OCCURRED_AT);
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(updatedUsageEvent);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, usageEventDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedUsageEventToMatchAllProperties(updatedUsageEvent);
    }

    @Test
    void putNonExistingUsageEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        usageEvent.setId(longCount.incrementAndGet());

        // Create the UsageEvent
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, usageEventDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchUsageEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        usageEvent.setId(longCount.incrementAndGet());

        // Create the UsageEvent
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamUsageEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        usageEvent.setId(longCount.incrementAndGet());

        // Create the UsageEvent
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateUsageEventWithPatch() throws Exception {
        // Initialize the database
        insertedUsageEvent = usageEventRepository.save(usageEvent).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the usageEvent using partial update
        UsageEvent partialUpdatedUsageEvent = new UsageEvent();
        partialUpdatedUsageEvent.setId(usageEvent.getId());

        partialUpdatedUsageEvent.feature(UPDATED_FEATURE).costUnits(UPDATED_COST_UNITS);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedUsageEvent.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedUsageEvent))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the UsageEvent in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertUsageEventUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedUsageEvent, usageEvent),
            getPersistedUsageEvent(usageEvent)
        );
    }

    @Test
    void fullUpdateUsageEventWithPatch() throws Exception {
        // Initialize the database
        insertedUsageEvent = usageEventRepository.save(usageEvent).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the usageEvent using partial update
        UsageEvent partialUpdatedUsageEvent = new UsageEvent();
        partialUpdatedUsageEvent.setId(usageEvent.getId());

        partialUpdatedUsageEvent.feature(UPDATED_FEATURE).costUnits(UPDATED_COST_UNITS).occurredAt(UPDATED_OCCURRED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedUsageEvent.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedUsageEvent))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the UsageEvent in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertUsageEventUpdatableFieldsEquals(partialUpdatedUsageEvent, getPersistedUsageEvent(partialUpdatedUsageEvent));
    }

    @Test
    void patchNonExistingUsageEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        usageEvent.setId(longCount.incrementAndGet());

        // Create the UsageEvent
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, usageEventDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchUsageEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        usageEvent.setId(longCount.incrementAndGet());

        // Create the UsageEvent
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamUsageEvent() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        usageEvent.setId(longCount.incrementAndGet());

        // Create the UsageEvent
        UsageEventDTO usageEventDTO = usageEventMapper.toDto(usageEvent);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(usageEventDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the UsageEvent in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteUsageEvent() {
        // Initialize the database
        insertedUsageEvent = usageEventRepository.save(usageEvent).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the usageEvent
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, usageEvent.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return usageEventRepository.count().block();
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

    protected UsageEvent getPersistedUsageEvent(UsageEvent usageEvent) {
        return usageEventRepository.findById(usageEvent.getId()).block();
    }

    protected void assertPersistedUsageEventToMatchAllProperties(UsageEvent expectedUsageEvent) {
        // Test fails because reactive api returns an empty object instead of null
        // assertUsageEventAllPropertiesEquals(expectedUsageEvent, getPersistedUsageEvent(expectedUsageEvent));
        assertUsageEventUpdatableFieldsEquals(expectedUsageEvent, getPersistedUsageEvent(expectedUsageEvent));
    }

    protected void assertPersistedUsageEventToMatchUpdatableProperties(UsageEvent expectedUsageEvent) {
        // Test fails because reactive api returns an empty object instead of null
        // assertUsageEventAllUpdatablePropertiesEquals(expectedUsageEvent, getPersistedUsageEvent(expectedUsageEvent));
        assertUsageEventUpdatableFieldsEquals(expectedUsageEvent, getPersistedUsageEvent(expectedUsageEvent));
    }
}
