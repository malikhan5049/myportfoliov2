package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.SaleSeasonAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.SaleSeasonDTO;
import com.okta.developer.mfg.service.mapper.SaleSeasonMapper;
import java.time.LocalDate;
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
 * Integration tests for the {@link SaleSeasonResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class SaleSeasonResourceIT {

    private static final String DEFAULT_KEY = "AAAAAAAAAA";
    private static final String UPDATED_KEY = "BBBBBBBBBB";

    private static final String DEFAULT_NAME_EN = "AAAAAAAAAA";
    private static final String UPDATED_NAME_EN = "BBBBBBBBBB";

    private static final String DEFAULT_NAME_AR = "AAAAAAAAAA";
    private static final String UPDATED_NAME_AR = "BBBBBBBBBB";

    private static final LocalDate DEFAULT_START_DATE = LocalDate.ofEpochDay(0L);
    private static final LocalDate UPDATED_START_DATE = LocalDate.parse("2026-12-13");

    private static final LocalDate DEFAULT_END_DATE = LocalDate.ofEpochDay(0L);
    private static final LocalDate UPDATED_END_DATE = LocalDate.parse("2026-12-13");

    private static final String DEFAULT_REGION = "AAAAAAAAAA";
    private static final String UPDATED_REGION = "BBBBBBBBBB";

    private static final String ENTITY_API_URL = "/api/sale-seasons";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private SaleSeasonRepository saleSeasonRepository;

    @Autowired
    private SaleSeasonMapper saleSeasonMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private SaleSeason saleSeason;

    private SaleSeason insertedSaleSeason;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static SaleSeason createEntity() {
        return new SaleSeason()
            .key(DEFAULT_KEY)
            .nameEn(DEFAULT_NAME_EN)
            .nameAr(DEFAULT_NAME_AR)
            .startDate(DEFAULT_START_DATE)
            .endDate(DEFAULT_END_DATE)
            .region(DEFAULT_REGION);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static SaleSeason createUpdatedEntity() {
        return new SaleSeason()
            .key(UPDATED_KEY)
            .nameEn(UPDATED_NAME_EN)
            .nameAr(UPDATED_NAME_AR)
            .startDate(UPDATED_START_DATE)
            .endDate(UPDATED_END_DATE)
            .region(UPDATED_REGION);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(SaleSeason.class).all().block();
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
        saleSeason = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedSaleSeason != null) {
            saleSeasonRepository.delete(insertedSaleSeason).block();
            insertedSaleSeason = null;
        }
        deleteEntities(template);
    }

    @Test
    void createSaleSeason() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the SaleSeason
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);
        var returnedSaleSeasonDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(SaleSeasonDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the SaleSeason in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedSaleSeason = saleSeasonMapper.toEntity(returnedSaleSeasonDTO);
        assertSaleSeasonUpdatableFieldsEquals(returnedSaleSeason, getPersistedSaleSeason(returnedSaleSeason));

        insertedSaleSeason = returnedSaleSeason;
    }

    @Test
    void createSaleSeasonWithExistingId() throws Exception {
        // Create the SaleSeason with an existing ID
        saleSeason.setId(1L);
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkKeyIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        saleSeason.setKey(null);

        // Create the SaleSeason, which fails.
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllSaleSeasons() {
        // Initialize the database
        insertedSaleSeason = saleSeasonRepository.save(saleSeason).block();

        // Get all the saleSeasonList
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
            .value(hasItem(saleSeason.getId().intValue()))
            .jsonPath("$.[*].key")
            .value(hasItem(DEFAULT_KEY))
            .jsonPath("$.[*].nameEn")
            .value(hasItem(DEFAULT_NAME_EN))
            .jsonPath("$.[*].nameAr")
            .value(hasItem(DEFAULT_NAME_AR))
            .jsonPath("$.[*].startDate")
            .value(hasItem(DEFAULT_START_DATE.toString()))
            .jsonPath("$.[*].endDate")
            .value(hasItem(DEFAULT_END_DATE.toString()))
            .jsonPath("$.[*].region")
            .value(hasItem(DEFAULT_REGION));
    }

    @Test
    void getSaleSeason() {
        // Initialize the database
        insertedSaleSeason = saleSeasonRepository.save(saleSeason).block();

        // Get the saleSeason
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, saleSeason.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(saleSeason.getId().intValue()))
            .jsonPath("$.key")
            .value(is(DEFAULT_KEY))
            .jsonPath("$.nameEn")
            .value(is(DEFAULT_NAME_EN))
            .jsonPath("$.nameAr")
            .value(is(DEFAULT_NAME_AR))
            .jsonPath("$.startDate")
            .value(is(DEFAULT_START_DATE.toString()))
            .jsonPath("$.endDate")
            .value(is(DEFAULT_END_DATE.toString()))
            .jsonPath("$.region")
            .value(is(DEFAULT_REGION));
    }

    @Test
    void getNonExistingSaleSeason() {
        // Get the saleSeason
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingSaleSeason() throws Exception {
        // Initialize the database
        insertedSaleSeason = saleSeasonRepository.save(saleSeason).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the saleSeason
        SaleSeason updatedSaleSeason = saleSeasonRepository.findById(saleSeason.getId()).block();
        updatedSaleSeason
            .key(UPDATED_KEY)
            .nameEn(UPDATED_NAME_EN)
            .nameAr(UPDATED_NAME_AR)
            .startDate(UPDATED_START_DATE)
            .endDate(UPDATED_END_DATE)
            .region(UPDATED_REGION);
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(updatedSaleSeason);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, saleSeasonDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedSaleSeasonToMatchAllProperties(updatedSaleSeason);
    }

    @Test
    void putNonExistingSaleSeason() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        saleSeason.setId(longCount.incrementAndGet());

        // Create the SaleSeason
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, saleSeasonDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchSaleSeason() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        saleSeason.setId(longCount.incrementAndGet());

        // Create the SaleSeason
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamSaleSeason() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        saleSeason.setId(longCount.incrementAndGet());

        // Create the SaleSeason
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateSaleSeasonWithPatch() throws Exception {
        // Initialize the database
        insertedSaleSeason = saleSeasonRepository.save(saleSeason).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the saleSeason using partial update
        SaleSeason partialUpdatedSaleSeason = new SaleSeason();
        partialUpdatedSaleSeason.setId(saleSeason.getId());

        partialUpdatedSaleSeason.nameAr(UPDATED_NAME_AR).startDate(UPDATED_START_DATE).endDate(UPDATED_END_DATE).region(UPDATED_REGION);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedSaleSeason.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedSaleSeason))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the SaleSeason in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertSaleSeasonUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedSaleSeason, saleSeason),
            getPersistedSaleSeason(saleSeason)
        );
    }

    @Test
    void fullUpdateSaleSeasonWithPatch() throws Exception {
        // Initialize the database
        insertedSaleSeason = saleSeasonRepository.save(saleSeason).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the saleSeason using partial update
        SaleSeason partialUpdatedSaleSeason = new SaleSeason();
        partialUpdatedSaleSeason.setId(saleSeason.getId());

        partialUpdatedSaleSeason
            .key(UPDATED_KEY)
            .nameEn(UPDATED_NAME_EN)
            .nameAr(UPDATED_NAME_AR)
            .startDate(UPDATED_START_DATE)
            .endDate(UPDATED_END_DATE)
            .region(UPDATED_REGION);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedSaleSeason.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedSaleSeason))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the SaleSeason in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertSaleSeasonUpdatableFieldsEquals(partialUpdatedSaleSeason, getPersistedSaleSeason(partialUpdatedSaleSeason));
    }

    @Test
    void patchNonExistingSaleSeason() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        saleSeason.setId(longCount.incrementAndGet());

        // Create the SaleSeason
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, saleSeasonDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchSaleSeason() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        saleSeason.setId(longCount.incrementAndGet());

        // Create the SaleSeason
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamSaleSeason() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        saleSeason.setId(longCount.incrementAndGet());

        // Create the SaleSeason
        SaleSeasonDTO saleSeasonDTO = saleSeasonMapper.toDto(saleSeason);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(saleSeasonDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the SaleSeason in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteSaleSeason() {
        // Initialize the database
        insertedSaleSeason = saleSeasonRepository.save(saleSeason).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the saleSeason
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, saleSeason.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return saleSeasonRepository.count().block();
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

    protected SaleSeason getPersistedSaleSeason(SaleSeason saleSeason) {
        return saleSeasonRepository.findById(saleSeason.getId()).block();
    }

    protected void assertPersistedSaleSeasonToMatchAllProperties(SaleSeason expectedSaleSeason) {
        // Test fails because reactive api returns an empty object instead of null
        // assertSaleSeasonAllPropertiesEquals(expectedSaleSeason, getPersistedSaleSeason(expectedSaleSeason));
        assertSaleSeasonUpdatableFieldsEquals(expectedSaleSeason, getPersistedSaleSeason(expectedSaleSeason));
    }

    protected void assertPersistedSaleSeasonToMatchUpdatableProperties(SaleSeason expectedSaleSeason) {
        // Test fails because reactive api returns an empty object instead of null
        // assertSaleSeasonAllUpdatablePropertiesEquals(expectedSaleSeason, getPersistedSaleSeason(expectedSaleSeason));
        assertSaleSeasonUpdatableFieldsEquals(expectedSaleSeason, getPersistedSaleSeason(expectedSaleSeason));
    }
}
