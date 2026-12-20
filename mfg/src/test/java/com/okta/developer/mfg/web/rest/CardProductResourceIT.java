package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.CardProductAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.repository.CardProductRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.CardProductDTO;
import com.okta.developer.mfg.service.mapper.CardProductMapper;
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
 * Integration tests for the {@link CardProductResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class CardProductResourceIT {

    private static final String DEFAULT_ISSUER = "AAAAAAAAAA";
    private static final String UPDATED_ISSUER = "BBBBBBBBBB";

    private static final String DEFAULT_NAME = "AAAAAAAAAA";
    private static final String UPDATED_NAME = "BBBBBBBBBB";

    private static final String DEFAULT_NETWORK = "AAAAAAAAAA";
    private static final String UPDATED_NETWORK = "BBBBBBBBBB";

    private static final String DEFAULT_TYPE = "AAAAAAAAAA";
    private static final String UPDATED_TYPE = "BBBBBBBBBB";

    private static final String DEFAULT_TIER = "AAAAAAAAAA";
    private static final String UPDATED_TIER = "BBBBBBBBBB";

    private static final String DEFAULT_IMAGE_URL = "AAAAAAAAAA";
    private static final String UPDATED_IMAGE_URL = "BBBBBBBBBB";

    private static final String ENTITY_API_URL = "/api/card-products";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private CardProductRepository cardProductRepository;

    @Autowired
    private CardProductMapper cardProductMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private CardProduct cardProduct;

    private CardProduct insertedCardProduct;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static CardProduct createEntity() {
        return new CardProduct()
            .issuer(DEFAULT_ISSUER)
            .name(DEFAULT_NAME)
            .network(DEFAULT_NETWORK)
            .type(DEFAULT_TYPE)
            .tier(DEFAULT_TIER)
            .imageUrl(DEFAULT_IMAGE_URL);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static CardProduct createUpdatedEntity() {
        return new CardProduct()
            .issuer(UPDATED_ISSUER)
            .name(UPDATED_NAME)
            .network(UPDATED_NETWORK)
            .type(UPDATED_TYPE)
            .tier(UPDATED_TIER)
            .imageUrl(UPDATED_IMAGE_URL);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(CardProduct.class).all().block();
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
        cardProduct = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedCardProduct != null) {
            cardProductRepository.delete(insertedCardProduct).block();
            insertedCardProduct = null;
        }
        deleteEntities(template);
    }

    @Test
    void createCardProduct() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the CardProduct
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);
        var returnedCardProductDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(CardProductDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the CardProduct in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedCardProduct = cardProductMapper.toEntity(returnedCardProductDTO);
        assertCardProductUpdatableFieldsEquals(returnedCardProduct, getPersistedCardProduct(returnedCardProduct));

        insertedCardProduct = returnedCardProduct;
    }

    @Test
    void createCardProductWithExistingId() throws Exception {
        // Create the CardProduct with an existing ID
        cardProduct.setId(1L);
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkIssuerIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        cardProduct.setIssuer(null);

        // Create the CardProduct, which fails.
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void checkNameIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        cardProduct.setName(null);

        // Create the CardProduct, which fails.
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllCardProducts() {
        // Initialize the database
        insertedCardProduct = cardProductRepository.save(cardProduct).block();

        // Get all the cardProductList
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
            .value(hasItem(cardProduct.getId().intValue()))
            .jsonPath("$.[*].issuer")
            .value(hasItem(DEFAULT_ISSUER))
            .jsonPath("$.[*].name")
            .value(hasItem(DEFAULT_NAME))
            .jsonPath("$.[*].network")
            .value(hasItem(DEFAULT_NETWORK))
            .jsonPath("$.[*].type")
            .value(hasItem(DEFAULT_TYPE))
            .jsonPath("$.[*].tier")
            .value(hasItem(DEFAULT_TIER))
            .jsonPath("$.[*].imageUrl")
            .value(hasItem(DEFAULT_IMAGE_URL));
    }

    @Test
    void getCardProduct() {
        // Initialize the database
        insertedCardProduct = cardProductRepository.save(cardProduct).block();

        // Get the cardProduct
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, cardProduct.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(cardProduct.getId().intValue()))
            .jsonPath("$.issuer")
            .value(is(DEFAULT_ISSUER))
            .jsonPath("$.name")
            .value(is(DEFAULT_NAME))
            .jsonPath("$.network")
            .value(is(DEFAULT_NETWORK))
            .jsonPath("$.type")
            .value(is(DEFAULT_TYPE))
            .jsonPath("$.tier")
            .value(is(DEFAULT_TIER))
            .jsonPath("$.imageUrl")
            .value(is(DEFAULT_IMAGE_URL));
    }

    @Test
    void getNonExistingCardProduct() {
        // Get the cardProduct
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingCardProduct() throws Exception {
        // Initialize the database
        insertedCardProduct = cardProductRepository.save(cardProduct).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the cardProduct
        CardProduct updatedCardProduct = cardProductRepository.findById(cardProduct.getId()).block();
        updatedCardProduct
            .issuer(UPDATED_ISSUER)
            .name(UPDATED_NAME)
            .network(UPDATED_NETWORK)
            .type(UPDATED_TYPE)
            .tier(UPDATED_TIER)
            .imageUrl(UPDATED_IMAGE_URL);
        CardProductDTO cardProductDTO = cardProductMapper.toDto(updatedCardProduct);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, cardProductDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedCardProductToMatchAllProperties(updatedCardProduct);
    }

    @Test
    void putNonExistingCardProduct() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        cardProduct.setId(longCount.incrementAndGet());

        // Create the CardProduct
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, cardProductDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchCardProduct() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        cardProduct.setId(longCount.incrementAndGet());

        // Create the CardProduct
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamCardProduct() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        cardProduct.setId(longCount.incrementAndGet());

        // Create the CardProduct
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateCardProductWithPatch() throws Exception {
        // Initialize the database
        insertedCardProduct = cardProductRepository.save(cardProduct).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the cardProduct using partial update
        CardProduct partialUpdatedCardProduct = new CardProduct();
        partialUpdatedCardProduct.setId(cardProduct.getId());

        partialUpdatedCardProduct.name(UPDATED_NAME).type(UPDATED_TYPE).tier(UPDATED_TIER).imageUrl(UPDATED_IMAGE_URL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedCardProduct.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedCardProduct))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the CardProduct in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertCardProductUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedCardProduct, cardProduct),
            getPersistedCardProduct(cardProduct)
        );
    }

    @Test
    void fullUpdateCardProductWithPatch() throws Exception {
        // Initialize the database
        insertedCardProduct = cardProductRepository.save(cardProduct).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the cardProduct using partial update
        CardProduct partialUpdatedCardProduct = new CardProduct();
        partialUpdatedCardProduct.setId(cardProduct.getId());

        partialUpdatedCardProduct
            .issuer(UPDATED_ISSUER)
            .name(UPDATED_NAME)
            .network(UPDATED_NETWORK)
            .type(UPDATED_TYPE)
            .tier(UPDATED_TIER)
            .imageUrl(UPDATED_IMAGE_URL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedCardProduct.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedCardProduct))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the CardProduct in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertCardProductUpdatableFieldsEquals(partialUpdatedCardProduct, getPersistedCardProduct(partialUpdatedCardProduct));
    }

    @Test
    void patchNonExistingCardProduct() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        cardProduct.setId(longCount.incrementAndGet());

        // Create the CardProduct
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, cardProductDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchCardProduct() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        cardProduct.setId(longCount.incrementAndGet());

        // Create the CardProduct
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamCardProduct() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        cardProduct.setId(longCount.incrementAndGet());

        // Create the CardProduct
        CardProductDTO cardProductDTO = cardProductMapper.toDto(cardProduct);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(cardProductDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the CardProduct in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteCardProduct() {
        // Initialize the database
        insertedCardProduct = cardProductRepository.save(cardProduct).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the cardProduct
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, cardProduct.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return cardProductRepository.count().block();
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

    protected CardProduct getPersistedCardProduct(CardProduct cardProduct) {
        return cardProductRepository.findById(cardProduct.getId()).block();
    }

    protected void assertPersistedCardProductToMatchAllProperties(CardProduct expectedCardProduct) {
        // Test fails because reactive api returns an empty object instead of null
        // assertCardProductAllPropertiesEquals(expectedCardProduct, getPersistedCardProduct(expectedCardProduct));
        assertCardProductUpdatableFieldsEquals(expectedCardProduct, getPersistedCardProduct(expectedCardProduct));
    }

    protected void assertPersistedCardProductToMatchUpdatableProperties(CardProduct expectedCardProduct) {
        // Test fails because reactive api returns an empty object instead of null
        // assertCardProductAllUpdatablePropertiesEquals(expectedCardProduct, getPersistedCardProduct(expectedCardProduct));
        assertCardProductUpdatableFieldsEquals(expectedCardProduct, getPersistedCardProduct(expectedCardProduct));
    }
}
