package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.MerchantAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.MerchantRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.MerchantDTO;
import com.okta.developer.mfg.service.mapper.MerchantMapper;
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
 * Integration tests for the {@link MerchantResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class MerchantResourceIT {

    private static final String DEFAULT_NAME_EN = "AAAAAAAAAA";
    private static final String UPDATED_NAME_EN = "BBBBBBBBBB";

    private static final String DEFAULT_NAME_AR = "AAAAAAAAAA";
    private static final String UPDATED_NAME_AR = "BBBBBBBBBB";

    private static final String DEFAULT_SLUG = "AAAAAAAAAA";
    private static final String UPDATED_SLUG = "BBBBBBBBBB";

    private static final OfferCategory DEFAULT_CATEGORY = OfferCategory.DINING;
    private static final OfferCategory UPDATED_CATEGORY = OfferCategory.ENTERTAINMENT;

    private static final String DEFAULT_LOGO = "AAAAAAAAAA";
    private static final String UPDATED_LOGO = "BBBBBBBBBB";

    private static final String DEFAULT_WEBSITE = "AAAAAAAAAA";
    private static final String UPDATED_WEBSITE = "BBBBBBBBBB";

    private static final String DEFAULT_PHONE = "AAAAAAAAAA";
    private static final String UPDATED_PHONE = "BBBBBBBBBB";

    private static final String DEFAULT_APP_URL = "AAAAAAAAAA";
    private static final String UPDATED_APP_URL = "BBBBBBBBBB";

    private static final String ENTITY_API_URL = "/api/merchants";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private MerchantMapper merchantMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private Merchant merchant;

    private Merchant insertedMerchant;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Merchant createEntity() {
        return new Merchant()
            .nameEn(DEFAULT_NAME_EN)
            .nameAr(DEFAULT_NAME_AR)
            .slug(DEFAULT_SLUG)
            .category(DEFAULT_CATEGORY)
            .logo(DEFAULT_LOGO)
            .website(DEFAULT_WEBSITE)
            .phone(DEFAULT_PHONE)
            .appUrl(DEFAULT_APP_URL);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static Merchant createUpdatedEntity() {
        return new Merchant()
            .nameEn(UPDATED_NAME_EN)
            .nameAr(UPDATED_NAME_AR)
            .slug(UPDATED_SLUG)
            .category(UPDATED_CATEGORY)
            .logo(UPDATED_LOGO)
            .website(UPDATED_WEBSITE)
            .phone(UPDATED_PHONE)
            .appUrl(UPDATED_APP_URL);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(Merchant.class).all().block();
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
        merchant = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedMerchant != null) {
            merchantRepository.delete(insertedMerchant).block();
            insertedMerchant = null;
        }
        deleteEntities(template);
    }

    @Test
    void createMerchant() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the Merchant
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);
        var returnedMerchantDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(MerchantDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the Merchant in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedMerchant = merchantMapper.toEntity(returnedMerchantDTO);
        assertMerchantUpdatableFieldsEquals(returnedMerchant, getPersistedMerchant(returnedMerchant));

        insertedMerchant = returnedMerchant;
    }

    @Test
    void createMerchantWithExistingId() throws Exception {
        // Create the Merchant with an existing ID
        merchant.setId(1L);
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkNameEnIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        merchant.setNameEn(null);

        // Create the Merchant, which fails.
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkSlugIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        merchant.setSlug(null);

        // Create the Merchant, which fails.
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkCategoryIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        merchant.setCategory(null);

        // Create the Merchant, which fails.
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllMerchants() {
        // Initialize the database
        insertedMerchant = merchantRepository.save(merchant).block();

        // Get all the merchantList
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
            .value(hasItem(merchant.getId().intValue()))
            .jsonPath("$.[*].nameEn")
            .value(hasItem(DEFAULT_NAME_EN))
            .jsonPath("$.[*].nameAr")
            .value(hasItem(DEFAULT_NAME_AR))
            .jsonPath("$.[*].slug")
            .value(hasItem(DEFAULT_SLUG))
            .jsonPath("$.[*].category")
            .value(hasItem(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.[*].logo")
            .value(hasItem(DEFAULT_LOGO))
            .jsonPath("$.[*].website")
            .value(hasItem(DEFAULT_WEBSITE))
            .jsonPath("$.[*].phone")
            .value(hasItem(DEFAULT_PHONE))
            .jsonPath("$.[*].appUrl")
            .value(hasItem(DEFAULT_APP_URL));
    }

    @Test
    void getMerchant() {
        // Initialize the database
        insertedMerchant = merchantRepository.save(merchant).block();

        // Get the merchant
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, merchant.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(merchant.getId().intValue()))
            .jsonPath("$.nameEn")
            .value(is(DEFAULT_NAME_EN))
            .jsonPath("$.nameAr")
            .value(is(DEFAULT_NAME_AR))
            .jsonPath("$.slug")
            .value(is(DEFAULT_SLUG))
            .jsonPath("$.category")
            .value(is(DEFAULT_CATEGORY.toString()))
            .jsonPath("$.logo")
            .value(is(DEFAULT_LOGO))
            .jsonPath("$.website")
            .value(is(DEFAULT_WEBSITE))
            .jsonPath("$.phone")
            .value(is(DEFAULT_PHONE))
            .jsonPath("$.appUrl")
            .value(is(DEFAULT_APP_URL));
    }

    @Test
    void getNonExistingMerchant() {
        // Get the merchant
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingMerchant() throws Exception {
        // Initialize the database
        insertedMerchant = merchantRepository.save(merchant).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the merchant
        Merchant updatedMerchant = merchantRepository.findById(merchant.getId()).block();
        updatedMerchant
            .nameEn(UPDATED_NAME_EN)
            .nameAr(UPDATED_NAME_AR)
            .slug(UPDATED_SLUG)
            .category(UPDATED_CATEGORY)
            .logo(UPDATED_LOGO)
            .website(UPDATED_WEBSITE)
            .phone(UPDATED_PHONE)
            .appUrl(UPDATED_APP_URL);
        MerchantDTO merchantDTO = merchantMapper.toDto(updatedMerchant);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, merchantDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedMerchantToMatchAllProperties(updatedMerchant);
    }

    @Test
    void putNonExistingMerchant() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        merchant.setId(longCount.incrementAndGet());

        // Create the Merchant
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, merchantDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchMerchant() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        merchant.setId(longCount.incrementAndGet());

        // Create the Merchant
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamMerchant() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        merchant.setId(longCount.incrementAndGet());

        // Create the Merchant
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateMerchantWithPatch() throws Exception {
        // Initialize the database
        insertedMerchant = merchantRepository.save(merchant).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the merchant using partial update
        Merchant partialUpdatedMerchant = new Merchant();
        partialUpdatedMerchant.setId(merchant.getId());

        partialUpdatedMerchant
            .nameEn(UPDATED_NAME_EN)
            .slug(UPDATED_SLUG)
            .category(UPDATED_CATEGORY)
            .website(UPDATED_WEBSITE)
            .appUrl(UPDATED_APP_URL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedMerchant.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedMerchant))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Merchant in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertMerchantUpdatableFieldsEquals(createUpdateProxyForBean(partialUpdatedMerchant, merchant), getPersistedMerchant(merchant));
    }

    @Test
    void fullUpdateMerchantWithPatch() throws Exception {
        // Initialize the database
        insertedMerchant = merchantRepository.save(merchant).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the merchant using partial update
        Merchant partialUpdatedMerchant = new Merchant();
        partialUpdatedMerchant.setId(merchant.getId());

        partialUpdatedMerchant
            .nameEn(UPDATED_NAME_EN)
            .nameAr(UPDATED_NAME_AR)
            .slug(UPDATED_SLUG)
            .category(UPDATED_CATEGORY)
            .logo(UPDATED_LOGO)
            .website(UPDATED_WEBSITE)
            .phone(UPDATED_PHONE)
            .appUrl(UPDATED_APP_URL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedMerchant.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedMerchant))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the Merchant in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertMerchantUpdatableFieldsEquals(partialUpdatedMerchant, getPersistedMerchant(partialUpdatedMerchant));
    }

    @Test
    void patchNonExistingMerchant() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        merchant.setId(longCount.incrementAndGet());

        // Create the Merchant
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, merchantDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchMerchant() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        merchant.setId(longCount.incrementAndGet());

        // Create the Merchant
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamMerchant() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        merchant.setId(longCount.incrementAndGet());

        // Create the Merchant
        MerchantDTO merchantDTO = merchantMapper.toDto(merchant);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(merchantDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the Merchant in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteMerchant() {
        // Initialize the database
        insertedMerchant = merchantRepository.save(merchant).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the merchant
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, merchant.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return merchantRepository.count().block();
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

    protected Merchant getPersistedMerchant(Merchant merchant) {
        return merchantRepository.findById(merchant.getId()).block();
    }

    protected void assertPersistedMerchantToMatchAllProperties(Merchant expectedMerchant) {
        // Test fails because reactive api returns an empty object instead of null
        // assertMerchantAllPropertiesEquals(expectedMerchant, getPersistedMerchant(expectedMerchant));
        assertMerchantUpdatableFieldsEquals(expectedMerchant, getPersistedMerchant(expectedMerchant));
    }

    protected void assertPersistedMerchantToMatchUpdatableProperties(Merchant expectedMerchant) {
        // Test fails because reactive api returns an empty object instead of null
        // assertMerchantAllUpdatablePropertiesEquals(expectedMerchant, getPersistedMerchant(expectedMerchant));
        assertMerchantUpdatableFieldsEquals(expectedMerchant, getPersistedMerchant(expectedMerchant));
    }
}
