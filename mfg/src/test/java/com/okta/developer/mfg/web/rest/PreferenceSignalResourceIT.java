package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.PreferenceSignalAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.PreferenceSignal;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.PreferenceSignalRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.PreferenceSignalDTO;
import com.okta.developer.mfg.service.mapper.PreferenceSignalMapper;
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
 * Integration tests for the {@link PreferenceSignalResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class PreferenceSignalResourceIT {

    private static final String DEFAULT_USER_KEY = "AAAAAAAAAA";
    private static final String UPDATED_USER_KEY = "BBBBBBBBBB";

    private static final OfferCategory DEFAULT_CATEGORY = OfferCategory.DINING;
    private static final OfferCategory UPDATED_CATEGORY = OfferCategory.ENTERTAINMENT;

    private static final String DEFAULT_ATTRIBUTE = "AAAAAAAAAA";
    private static final String UPDATED_ATTRIBUTE = "BBBBBBBBBB";

    private static final Double DEFAULT_WEIGHT = 1D;
    private static final Double UPDATED_WEIGHT = 2D;

    private static final Instant DEFAULT_UPDATED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_UPDATED_AT = Instant.ofEpochMilli(1797131687528L);

    private static final String ENTITY_API_URL = "/api/preference-signals";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private PreferenceSignalRepository preferenceSignalRepository;

    @Autowired
    private PreferenceSignalMapper preferenceSignalMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private PreferenceSignal preferenceSignal;

    private PreferenceSignal insertedPreferenceSignal;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static PreferenceSignal createEntity() {
        return new PreferenceSignal()
            .userKey(DEFAULT_USER_KEY)
            .category(DEFAULT_CATEGORY)
            .attribute(DEFAULT_ATTRIBUTE)
            .weight(DEFAULT_WEIGHT)
            .updatedAt(DEFAULT_UPDATED_AT);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static PreferenceSignal createUpdatedEntity() {
        return new PreferenceSignal()
            .userKey(UPDATED_USER_KEY)
            .category(UPDATED_CATEGORY)
            .attribute(UPDATED_ATTRIBUTE)
            .weight(UPDATED_WEIGHT)
            .updatedAt(UPDATED_UPDATED_AT);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(PreferenceSignal.class).all().block();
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
        preferenceSignal = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedPreferenceSignal != null) {
            preferenceSignalRepository.delete(insertedPreferenceSignal).block();
            insertedPreferenceSignal = null;
        }
        deleteEntities(template);
    }

    @Test
    void createPreferenceSignal() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the PreferenceSignal
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);
        var returnedPreferenceSignalDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(PreferenceSignalDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the PreferenceSignal in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedPreferenceSignal = preferenceSignalMapper.toEntity(returnedPreferenceSignalDTO);
        assertPreferenceSignalUpdatableFieldsEquals(returnedPreferenceSignal, getPersistedPreferenceSignal(returnedPreferenceSignal));

        insertedPreferenceSignal = returnedPreferenceSignal;
    }

    @Test
    void createPreferenceSignalWithExistingId() throws Exception {
        // Create the PreferenceSignal with an existing ID
        preferenceSignal.setId(1L);
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkUserKeyIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        preferenceSignal.setUserKey(null);

        // Create the PreferenceSignal, which fails.
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllPreferenceSignals() {
        // Initialize the database
        insertedPreferenceSignal = preferenceSignalRepository.save(preferenceSignal).block();

        // Get all the preferenceSignalList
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
            .value(hasItem(preferenceSignal.getId().intValue()))
            .jsonPath("$.[*].userKey")
            .value(hasItem(DEFAULT_USER_KEY))
            .jsonPath("$.[*].category")
            .value(hasItem(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.[*].attribute")
            .value(hasItem(DEFAULT_ATTRIBUTE))
            .jsonPath("$.[*].weight")
            .value(hasItem(DEFAULT_WEIGHT))
            .jsonPath("$.[*].updatedAt")
            .value(hasItem(DEFAULT_UPDATED_AT.toString()));
    }

    @Test
    void getPreferenceSignal() {
        // Initialize the database
        insertedPreferenceSignal = preferenceSignalRepository.save(preferenceSignal).block();

        // Get the preferenceSignal
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, preferenceSignal.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(preferenceSignal.getId().intValue()))
            .jsonPath("$.userKey")
            .value(is(DEFAULT_USER_KEY))
            .jsonPath("$.category")
            .value(is(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.attribute")
            .value(is(DEFAULT_ATTRIBUTE))
            .jsonPath("$.weight")
            .value(is(DEFAULT_WEIGHT))
            .jsonPath("$.updatedAt")
            .value(is(DEFAULT_UPDATED_AT.toString()));
    }

    @Test
    void getNonExistingPreferenceSignal() {
        // Get the preferenceSignal
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingPreferenceSignal() throws Exception {
        // Initialize the database
        insertedPreferenceSignal = preferenceSignalRepository.save(preferenceSignal).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the preferenceSignal
        PreferenceSignal updatedPreferenceSignal = preferenceSignalRepository.findById(preferenceSignal.getId()).block();
        updatedPreferenceSignal
            .userKey(UPDATED_USER_KEY)
            .category(UPDATED_CATEGORY)
            .attribute(UPDATED_ATTRIBUTE)
            .weight(UPDATED_WEIGHT)
            .updatedAt(UPDATED_UPDATED_AT);
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(updatedPreferenceSignal);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, preferenceSignalDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedPreferenceSignalToMatchAllProperties(updatedPreferenceSignal);
    }

    @Test
    void putNonExistingPreferenceSignal() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        preferenceSignal.setId(longCount.incrementAndGet());

        // Create the PreferenceSignal
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, preferenceSignalDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchPreferenceSignal() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        preferenceSignal.setId(longCount.incrementAndGet());

        // Create the PreferenceSignal
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamPreferenceSignal() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        preferenceSignal.setId(longCount.incrementAndGet());

        // Create the PreferenceSignal
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdatePreferenceSignalWithPatch() throws Exception {
        // Initialize the database
        insertedPreferenceSignal = preferenceSignalRepository.save(preferenceSignal).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the preferenceSignal using partial update
        PreferenceSignal partialUpdatedPreferenceSignal = new PreferenceSignal();
        partialUpdatedPreferenceSignal.setId(preferenceSignal.getId());

        partialUpdatedPreferenceSignal.category(UPDATED_CATEGORY).updatedAt(UPDATED_UPDATED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedPreferenceSignal.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedPreferenceSignal))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the PreferenceSignal in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPreferenceSignalUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedPreferenceSignal, preferenceSignal),
            getPersistedPreferenceSignal(preferenceSignal)
        );
    }

    @Test
    void fullUpdatePreferenceSignalWithPatch() throws Exception {
        // Initialize the database
        insertedPreferenceSignal = preferenceSignalRepository.save(preferenceSignal).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the preferenceSignal using partial update
        PreferenceSignal partialUpdatedPreferenceSignal = new PreferenceSignal();
        partialUpdatedPreferenceSignal.setId(preferenceSignal.getId());

        partialUpdatedPreferenceSignal
            .userKey(UPDATED_USER_KEY)
            .category(UPDATED_CATEGORY)
            .attribute(UPDATED_ATTRIBUTE)
            .weight(UPDATED_WEIGHT)
            .updatedAt(UPDATED_UPDATED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedPreferenceSignal.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedPreferenceSignal))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the PreferenceSignal in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPreferenceSignalUpdatableFieldsEquals(
            partialUpdatedPreferenceSignal,
            getPersistedPreferenceSignal(partialUpdatedPreferenceSignal)
        );
    }

    @Test
    void patchNonExistingPreferenceSignal() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        preferenceSignal.setId(longCount.incrementAndGet());

        // Create the PreferenceSignal
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, preferenceSignalDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchPreferenceSignal() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        preferenceSignal.setId(longCount.incrementAndGet());

        // Create the PreferenceSignal
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamPreferenceSignal() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        preferenceSignal.setId(longCount.incrementAndGet());

        // Create the PreferenceSignal
        PreferenceSignalDTO preferenceSignalDTO = preferenceSignalMapper.toDto(preferenceSignal);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(preferenceSignalDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the PreferenceSignal in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deletePreferenceSignal() {
        // Initialize the database
        insertedPreferenceSignal = preferenceSignalRepository.save(preferenceSignal).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the preferenceSignal
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, preferenceSignal.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return preferenceSignalRepository.count().block();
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

    protected PreferenceSignal getPersistedPreferenceSignal(PreferenceSignal preferenceSignal) {
        return preferenceSignalRepository.findById(preferenceSignal.getId()).block();
    }

    protected void assertPersistedPreferenceSignalToMatchAllProperties(PreferenceSignal expectedPreferenceSignal) {
        // Test fails because reactive api returns an empty object instead of null
        // assertPreferenceSignalAllPropertiesEquals(expectedPreferenceSignal, getPersistedPreferenceSignal(expectedPreferenceSignal));
        assertPreferenceSignalUpdatableFieldsEquals(expectedPreferenceSignal, getPersistedPreferenceSignal(expectedPreferenceSignal));
    }

    protected void assertPersistedPreferenceSignalToMatchUpdatableProperties(PreferenceSignal expectedPreferenceSignal) {
        // Test fails because reactive api returns an empty object instead of null
        // assertPreferenceSignalAllUpdatablePropertiesEquals(expectedPreferenceSignal, getPersistedPreferenceSignal(expectedPreferenceSignal));
        assertPreferenceSignalUpdatableFieldsEquals(expectedPreferenceSignal, getPersistedPreferenceSignal(expectedPreferenceSignal));
    }
}
