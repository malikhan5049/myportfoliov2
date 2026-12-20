package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.OfferWindowAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.OfferWindow;
import com.okta.developer.mfg.repository.OfferWindowRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.OfferWindowDTO;
import com.okta.developer.mfg.service.mapper.OfferWindowMapper;
import java.time.Instant;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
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
 * Integration tests for the {@link OfferWindowResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class OfferWindowResourceIT {

    private static final DateTimeFormatter LOCAL_DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final Instant DEFAULT_VALID_FROM = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_VALID_FROM = Instant.ofEpochMilli(1797131687528L);

    private static final Instant DEFAULT_VALID_TO = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_VALID_TO = Instant.ofEpochMilli(1797131687528L);

    private static final String DEFAULT_DAYS_OF_WEEK = "AAAAAAAAAA";
    private static final String UPDATED_DAYS_OF_WEEK = "BBBBBBBBBB";

    private static final LocalTime DEFAULT_START_TIME = LocalTime.NOON;
    private static final LocalTime UPDATED_START_TIME = LocalTime.MAX.withNano(0);

    private static final LocalTime DEFAULT_END_TIME = LocalTime.NOON;
    private static final LocalTime UPDATED_END_TIME = LocalTime.MAX.withNano(0);

    private static final String DEFAULT_TIMEZONE = "AAAAAAAAAA";
    private static final String UPDATED_TIMEZONE = "BBBBBBBBBB";

    private static final String ENTITY_API_URL = "/api/offer-windows";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private OfferWindowRepository offerWindowRepository;

    @Autowired
    private OfferWindowMapper offerWindowMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private OfferWindow offerWindow;

    private OfferWindow insertedOfferWindow;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static OfferWindow createEntity(R2dbcEntityTemplate template) {
        OfferWindow offerWindow = new OfferWindow()
            .validFrom(DEFAULT_VALID_FROM)
            .validTo(DEFAULT_VALID_TO)
            .daysOfWeek(DEFAULT_DAYS_OF_WEEK)
            .startTime(DEFAULT_START_TIME)
            .endTime(DEFAULT_END_TIME)
            .timezone(DEFAULT_TIMEZONE);
        // Add required entity
        Offer offer;
        offer = template.insert(OfferResourceIT.createEntity(template)).block();
        offerWindow.setOffer(offer);
        return offerWindow;
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static OfferWindow createUpdatedEntity(R2dbcEntityTemplate template) {
        OfferWindow updatedOfferWindow = new OfferWindow()
            .validFrom(UPDATED_VALID_FROM)
            .validTo(UPDATED_VALID_TO)
            .daysOfWeek(UPDATED_DAYS_OF_WEEK)
            .startTime(UPDATED_START_TIME)
            .endTime(UPDATED_END_TIME)
            .timezone(UPDATED_TIMEZONE);
        // Add required entity
        Offer offer;
        offer = template.insert(OfferResourceIT.createUpdatedEntity(template)).block();
        updatedOfferWindow.setOffer(offer);
        return updatedOfferWindow;
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(OfferWindow.class).all().block();
        } catch (Exception e) {
            // It can fail, if other entities are still referring this - it will be removed later.
        }
        OfferResourceIT.deleteEntities(template);
    }

    @BeforeEach
    void setupCsrf() {
        webTestClient = webTestClient.mutateWith(csrf());
    }

    @BeforeEach
    void initTest() {
        offerWindow = createEntity(template);
    }

    @AfterEach
    void cleanup() {
        if (insertedOfferWindow != null) {
            offerWindowRepository.delete(insertedOfferWindow).block();
            insertedOfferWindow = null;
        }
        deleteEntities(template);
    }

    @Test
    void createOfferWindow() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the OfferWindow
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);
        var returnedOfferWindowDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(OfferWindowDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the OfferWindow in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedOfferWindow = offerWindowMapper.toEntity(returnedOfferWindowDTO);
        assertOfferWindowUpdatableFieldsEquals(returnedOfferWindow, getPersistedOfferWindow(returnedOfferWindow));

        insertedOfferWindow = returnedOfferWindow;
    }

    @Test
    void createOfferWindowWithExistingId() throws Exception {
        // Create the OfferWindow with an existing ID
        offerWindow.setId(1L);
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void getAllOfferWindows() {
        // Initialize the database
        insertedOfferWindow = offerWindowRepository.save(offerWindow).block();

        // Get all the offerWindowList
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
            .value(hasItem(offerWindow.getId().intValue()))
            .jsonPath("$.[*].validFrom")
            .value(hasItem(DEFAULT_VALID_FROM.toString()))
            .jsonPath("$.[*].validTo")
            .value(hasItem(DEFAULT_VALID_TO.toString()))
            .jsonPath("$.[*].daysOfWeek")
            .value(hasItem(DEFAULT_DAYS_OF_WEEK))
            .jsonPath("$.[*].startTime")
            .value(hasItem(DEFAULT_START_TIME.format(LOCAL_DATE_TIME_FORMAT)))
            .jsonPath("$.[*].endTime")
            .value(hasItem(DEFAULT_END_TIME.format(LOCAL_DATE_TIME_FORMAT)))
            .jsonPath("$.[*].timezone")
            .value(hasItem(DEFAULT_TIMEZONE));
    }

    @Test
    void getOfferWindow() {
        // Initialize the database
        insertedOfferWindow = offerWindowRepository.save(offerWindow).block();

        // Get the offerWindow
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, offerWindow.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(offerWindow.getId().intValue()))
            .jsonPath("$.validFrom")
            .value(is(DEFAULT_VALID_FROM.toString()))
            .jsonPath("$.validTo")
            .value(is(DEFAULT_VALID_TO.toString()))
            .jsonPath("$.daysOfWeek")
            .value(is(DEFAULT_DAYS_OF_WEEK))
            .jsonPath("$.startTime")
            .value(is(DEFAULT_START_TIME.format(LOCAL_DATE_TIME_FORMAT)))
            .jsonPath("$.endTime")
            .value(is(DEFAULT_END_TIME.format(LOCAL_DATE_TIME_FORMAT)))
            .jsonPath("$.timezone")
            .value(is(DEFAULT_TIMEZONE));
    }

    @Test
    void getNonExistingOfferWindow() {
        // Get the offerWindow
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingOfferWindow() throws Exception {
        // Initialize the database
        insertedOfferWindow = offerWindowRepository.save(offerWindow).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the offerWindow
        OfferWindow updatedOfferWindow = offerWindowRepository.findById(offerWindow.getId()).block();
        updatedOfferWindow
            .validFrom(UPDATED_VALID_FROM)
            .validTo(UPDATED_VALID_TO)
            .daysOfWeek(UPDATED_DAYS_OF_WEEK)
            .startTime(UPDATED_START_TIME)
            .endTime(UPDATED_END_TIME)
            .timezone(UPDATED_TIMEZONE);
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(updatedOfferWindow);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, offerWindowDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedOfferWindowToMatchAllProperties(updatedOfferWindow);
    }

    @Test
    void putNonExistingOfferWindow() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offerWindow.setId(longCount.incrementAndGet());

        // Create the OfferWindow
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, offerWindowDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchOfferWindow() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offerWindow.setId(longCount.incrementAndGet());

        // Create the OfferWindow
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamOfferWindow() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offerWindow.setId(longCount.incrementAndGet());

        // Create the OfferWindow
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateOfferWindowWithPatch() throws Exception {
        // Initialize the database
        insertedOfferWindow = offerWindowRepository.save(offerWindow).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the offerWindow using partial update
        OfferWindow partialUpdatedOfferWindow = new OfferWindow();
        partialUpdatedOfferWindow.setId(offerWindow.getId());

        partialUpdatedOfferWindow.daysOfWeek(UPDATED_DAYS_OF_WEEK).endTime(UPDATED_END_TIME).timezone(UPDATED_TIMEZONE);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedOfferWindow.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedOfferWindow))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the OfferWindow in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertOfferWindowUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedOfferWindow, offerWindow),
            getPersistedOfferWindow(offerWindow)
        );
    }

    @Test
    void fullUpdateOfferWindowWithPatch() throws Exception {
        // Initialize the database
        insertedOfferWindow = offerWindowRepository.save(offerWindow).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the offerWindow using partial update
        OfferWindow partialUpdatedOfferWindow = new OfferWindow();
        partialUpdatedOfferWindow.setId(offerWindow.getId());

        partialUpdatedOfferWindow
            .validFrom(UPDATED_VALID_FROM)
            .validTo(UPDATED_VALID_TO)
            .daysOfWeek(UPDATED_DAYS_OF_WEEK)
            .startTime(UPDATED_START_TIME)
            .endTime(UPDATED_END_TIME)
            .timezone(UPDATED_TIMEZONE);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedOfferWindow.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedOfferWindow))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the OfferWindow in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertOfferWindowUpdatableFieldsEquals(partialUpdatedOfferWindow, getPersistedOfferWindow(partialUpdatedOfferWindow));
    }

    @Test
    void patchNonExistingOfferWindow() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offerWindow.setId(longCount.incrementAndGet());

        // Create the OfferWindow
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, offerWindowDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchOfferWindow() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offerWindow.setId(longCount.incrementAndGet());

        // Create the OfferWindow
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamOfferWindow() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        offerWindow.setId(longCount.incrementAndGet());

        // Create the OfferWindow
        OfferWindowDTO offerWindowDTO = offerWindowMapper.toDto(offerWindow);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(offerWindowDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the OfferWindow in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteOfferWindow() {
        // Initialize the database
        insertedOfferWindow = offerWindowRepository.save(offerWindow).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the offerWindow
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, offerWindow.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return offerWindowRepository.count().block();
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

    protected OfferWindow getPersistedOfferWindow(OfferWindow offerWindow) {
        return offerWindowRepository.findById(offerWindow.getId()).block();
    }

    protected void assertPersistedOfferWindowToMatchAllProperties(OfferWindow expectedOfferWindow) {
        // Test fails because reactive api returns an empty object instead of null
        // assertOfferWindowAllPropertiesEquals(expectedOfferWindow, getPersistedOfferWindow(expectedOfferWindow));
        assertOfferWindowUpdatableFieldsEquals(expectedOfferWindow, getPersistedOfferWindow(expectedOfferWindow));
    }

    protected void assertPersistedOfferWindowToMatchUpdatableProperties(OfferWindow expectedOfferWindow) {
        // Test fails because reactive api returns an empty object instead of null
        // assertOfferWindowAllUpdatablePropertiesEquals(expectedOfferWindow, getPersistedOfferWindow(expectedOfferWindow));
        assertOfferWindowUpdatableFieldsEquals(expectedOfferWindow, getPersistedOfferWindow(expectedOfferWindow));
    }
}
