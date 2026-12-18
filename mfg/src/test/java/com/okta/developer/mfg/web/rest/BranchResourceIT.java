package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.BranchAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.Branch;
import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.repository.BranchRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.BranchDTO;
import com.okta.developer.mfg.service.mapper.BranchMapper;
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
 * Integration tests for the {@link BranchResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class BranchResourceIT {

    private static final String DEFAULT_ADDRESS_EN = "AAAAAAAAAA";
    private static final String UPDATED_ADDRESS_EN = "BBBBBBBBBB";

    private static final String DEFAULT_ADDRESS_AR = "AAAAAAAAAA";
    private static final String UPDATED_ADDRESS_AR = "BBBBBBBBBB";

    private static final String DEFAULT_CITY = "AAAAAAAAAA";
    private static final String UPDATED_CITY = "BBBBBBBBBB";

    private static final Double DEFAULT_LATITUDE = 1D;
    private static final Double UPDATED_LATITUDE = 2D;

    private static final Double DEFAULT_LONGITUDE = 1D;
    private static final Double UPDATED_LONGITUDE = 2D;

    private static final String DEFAULT_PLACE_ID = "AAAAAAAAAA";
    private static final String UPDATED_PLACE_ID = "BBBBBBBBBB";

    private static final String DEFAULT_HOURS = "AAAAAAAAAA";
    private static final String UPDATED_HOURS = "BBBBBBBBBB";

    private static final Instant DEFAULT_VERIFIED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_VERIFIED_AT = Instant.ofEpochMilli(1797131687528L);

    private static final String ENTITY_API_URL = "/api/branches";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private BranchRepository branchRepository;

    @Autowired
    private BranchMapper branchMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private Branch branch;

    private Branch insertedBranch;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Branch createEntity(R2dbcEntityTemplate template) {
        Branch branch = new Branch()
            .addressEn(DEFAULT_ADDRESS_EN)
            .addressAr(DEFAULT_ADDRESS_AR)
            .city(DEFAULT_CITY)
            .latitude(DEFAULT_LATITUDE)
            .longitude(DEFAULT_LONGITUDE)
            .placeId(DEFAULT_PLACE_ID)
            .hours(DEFAULT_HOURS)
            .verifiedAt(DEFAULT_VERIFIED_AT);
        // Add required entity
        Merchant merchant;
        merchant = template.insert(MerchantResourceIT.createEntity()).block();
        branch.setMerchant(merchant);
        return branch;
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Branch createUpdatedEntity(R2dbcEntityTemplate template) {
        Branch updatedBranch = new Branch()
            .addressEn(UPDATED_ADDRESS_EN)
            .addressAr(UPDATED_ADDRESS_AR)
            .city(UPDATED_CITY)
            .latitude(UPDATED_LATITUDE)
            .longitude(UPDATED_LONGITUDE)
            .placeId(UPDATED_PLACE_ID)
            .hours(UPDATED_HOURS)
            .verifiedAt(UPDATED_VERIFIED_AT);
        // Add required entity
        Merchant merchant;
        merchant = template.insert(MerchantResourceIT.createUpdatedEntity()).block();
        updatedBranch.setMerchant(merchant);
        return updatedBranch;
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(Branch.class).all().block();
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
        branch = createEntity(template);
    }

    @AfterEach
    void cleanup() {
        if (insertedBranch != null) {
            branchRepository.delete(insertedBranch).block();
            insertedBranch = null;
        }
        deleteEntities(template);
    }

    @Test
    void createBranch() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the Branch
        BranchDTO branchDTO = branchMapper.toDto(branch);
        var returnedBranchDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(BranchDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the Branch in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedBranch = branchMapper.toEntity(returnedBranchDTO);
        assertBranchUpdatableFieldsEquals(returnedBranch, getPersistedBranch(returnedBranch));

        insertedBranch = returnedBranch;
    }

    @Test
    void createBranchWithExistingId() throws Exception {
        // Create the Branch with an existing ID
        branch.setId(1L);
        BranchDTO branchDTO = branchMapper.toDto(branch);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkCityIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        branch.setCity(null);

        // Create the Branch, which fails.
        BranchDTO branchDTO = branchMapper.toDto(branch);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkLatitudeIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        branch.setLatitude(null);

        // Create the Branch, which fails.
        BranchDTO branchDTO = branchMapper.toDto(branch);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkLongitudeIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        branch.setLongitude(null);

        // Create the Branch, which fails.
        BranchDTO branchDTO = branchMapper.toDto(branch);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllBranches() {
        // Initialize the database
        insertedBranch = branchRepository.save(branch).block();

        // Get all the branchList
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
            .value(hasItem(branch.getId().intValue()))
            .jsonPath("$.[*].addressEn")
            .value(hasItem(DEFAULT_ADDRESS_EN))
            .jsonPath("$.[*].addressAr")
            .value(hasItem(DEFAULT_ADDRESS_AR))
            .jsonPath("$.[*].city")
            .value(hasItem(DEFAULT_CITY))
            .jsonPath("$.[*].latitude")
            .value(hasItem(DEFAULT_LATITUDE))
            .jsonPath("$.[*].longitude")
            .value(hasItem(DEFAULT_LONGITUDE))
            .jsonPath("$.[*].placeId")
            .value(hasItem(DEFAULT_PLACE_ID))
            .jsonPath("$.[*].hours")
            .value(hasItem(DEFAULT_HOURS))
            .jsonPath("$.[*].verifiedAt")
            .value(hasItem(DEFAULT_VERIFIED_AT.toString()));
    }

    @Test
    void getBranch() {
        // Initialize the database
        insertedBranch = branchRepository.save(branch).block();

        // Get the branch
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, branch.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(branch.getId().intValue()))
            .jsonPath("$.addressEn")
            .value(is(DEFAULT_ADDRESS_EN))
            .jsonPath("$.addressAr")
            .value(is(DEFAULT_ADDRESS_AR))
            .jsonPath("$.city")
            .value(is(DEFAULT_CITY))
            .jsonPath("$.latitude")
            .value(is(DEFAULT_LATITUDE))
            .jsonPath("$.longitude")
            .value(is(DEFAULT_LONGITUDE))
            .jsonPath("$.placeId")
            .value(is(DEFAULT_PLACE_ID))
            .jsonPath("$.hours")
            .value(is(DEFAULT_HOURS))
            .jsonPath("$.verifiedAt")
            .value(is(DEFAULT_VERIFIED_AT.toString()));
    }

    @Test
    void getNonExistingBranch() {
        // Get the branch
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingBranch() throws Exception {
        // Initialize the database
        insertedBranch = branchRepository.save(branch).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the branch
        Branch updatedBranch = branchRepository.findById(branch.getId()).block();
        updatedBranch
            .addressEn(UPDATED_ADDRESS_EN)
            .addressAr(UPDATED_ADDRESS_AR)
            .city(UPDATED_CITY)
            .latitude(UPDATED_LATITUDE)
            .longitude(UPDATED_LONGITUDE)
            .placeId(UPDATED_PLACE_ID)
            .hours(UPDATED_HOURS)
            .verifiedAt(UPDATED_VERIFIED_AT);
        BranchDTO branchDTO = branchMapper.toDto(updatedBranch);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, branchDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedBranchToMatchAllProperties(updatedBranch);
    }

    @Test
    void putNonExistingBranch() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        branch.setId(longCount.incrementAndGet());

        // Create the Branch
        BranchDTO branchDTO = branchMapper.toDto(branch);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, branchDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchBranch() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        branch.setId(longCount.incrementAndGet());

        // Create the Branch
        BranchDTO branchDTO = branchMapper.toDto(branch);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamBranch() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        branch.setId(longCount.incrementAndGet());

        // Create the Branch
        BranchDTO branchDTO = branchMapper.toDto(branch);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateBranchWithPatch() throws Exception {
        // Initialize the database
        insertedBranch = branchRepository.save(branch).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the branch using partial update
        Branch partialUpdatedBranch = new Branch();
        partialUpdatedBranch.setId(branch.getId());

        partialUpdatedBranch.addressEn(UPDATED_ADDRESS_EN).city(UPDATED_CITY).longitude(UPDATED_LONGITUDE).hours(UPDATED_HOURS);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedBranch.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedBranch))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Branch in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertBranchUpdatableFieldsEquals(createUpdateProxyForBean(partialUpdatedBranch, branch), getPersistedBranch(branch));
    }

    @Test
    void fullUpdateBranchWithPatch() throws Exception {
        // Initialize the database
        insertedBranch = branchRepository.save(branch).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the branch using partial update
        Branch partialUpdatedBranch = new Branch();
        partialUpdatedBranch.setId(branch.getId());

        partialUpdatedBranch
            .addressEn(UPDATED_ADDRESS_EN)
            .addressAr(UPDATED_ADDRESS_AR)
            .city(UPDATED_CITY)
            .latitude(UPDATED_LATITUDE)
            .longitude(UPDATED_LONGITUDE)
            .placeId(UPDATED_PLACE_ID)
            .hours(UPDATED_HOURS)
            .verifiedAt(UPDATED_VERIFIED_AT);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedBranch.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedBranch))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Branch in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertBranchUpdatableFieldsEquals(partialUpdatedBranch, getPersistedBranch(partialUpdatedBranch));
    }

    @Test
    void patchNonExistingBranch() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        branch.setId(longCount.incrementAndGet());

        // Create the Branch
        BranchDTO branchDTO = branchMapper.toDto(branch);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, branchDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchBranch() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        branch.setId(longCount.incrementAndGet());

        // Create the Branch
        BranchDTO branchDTO = branchMapper.toDto(branch);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamBranch() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        branch.setId(longCount.incrementAndGet());

        // Create the Branch
        BranchDTO branchDTO = branchMapper.toDto(branch);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(branchDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Branch in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteBranch() {
        // Initialize the database
        insertedBranch = branchRepository.save(branch).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the branch
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, branch.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return branchRepository.count().block();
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

    protected Branch getPersistedBranch(Branch branch) {
        return branchRepository.findById(branch.getId()).block();
    }

    protected void assertPersistedBranchToMatchAllProperties(Branch expectedBranch) {
        // Test fails because reactive api returns an empty object instead of null
        // assertBranchAllPropertiesEquals(expectedBranch, getPersistedBranch(expectedBranch));
        assertBranchUpdatableFieldsEquals(expectedBranch, getPersistedBranch(expectedBranch));
    }

    protected void assertPersistedBranchToMatchUpdatableProperties(Branch expectedBranch) {
        // Test fails because reactive api returns an empty object instead of null
        // assertBranchAllUpdatablePropertiesEquals(expectedBranch, getPersistedBranch(expectedBranch));
        assertBranchUpdatableFieldsEquals(expectedBranch, getPersistedBranch(expectedBranch));
    }
}
