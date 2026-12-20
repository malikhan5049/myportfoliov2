package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.UserCardAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.UserCard;
import com.okta.developer.mfg.repository.UserCardRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.UserCardDTO;
import com.okta.developer.mfg.service.mapper.UserCardMapper;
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
 * Integration tests for the {@link UserCardResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class UserCardResourceIT {

    private static final String DEFAULT_USER_KEY = "AAAAAAAAAA";
    private static final String UPDATED_USER_KEY = "BBBBBBBBBB";

    private static final String DEFAULT_LABEL = "AAAAAAAAAA";
    private static final String UPDATED_LABEL = "BBBBBBBBBB";

    private static final String ENTITY_API_URL = "/api/user-cards";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private UserCardRepository userCardRepository;

    @Autowired
    private UserCardMapper userCardMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private UserCard userCard;

    private UserCard insertedUserCard;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static UserCard createEntity(R2dbcEntityTemplate template) {
        UserCard userCard = new UserCard().userKey(DEFAULT_USER_KEY).label(DEFAULT_LABEL);
        // Add required entity
        CardProduct cardProduct;
        cardProduct = template.insert(CardProductResourceIT.createEntity()).block();
        userCard.setCardProduct(cardProduct);
        return userCard;
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static UserCard createUpdatedEntity(R2dbcEntityTemplate template) {
        UserCard updatedUserCard = new UserCard().userKey(UPDATED_USER_KEY).label(UPDATED_LABEL);
        // Add required entity
        CardProduct cardProduct;
        cardProduct = template.insert(CardProductResourceIT.createUpdatedEntity()).block();
        updatedUserCard.setCardProduct(cardProduct);
        return updatedUserCard;
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(UserCard.class).all().block();
        } catch (Exception e) {
            // It can fail, if other entities are still referring this - it will be removed later.
        }
        CardProductResourceIT.deleteEntities(template);
    }

    @BeforeEach
    void setupCsrf() {
        webTestClient = webTestClient.mutateWith(csrf());
    }

    @BeforeEach
    void initTest() {
        userCard = createEntity(template);
    }

    @AfterEach
    void cleanup() {
        if (insertedUserCard != null) {
            userCardRepository.delete(insertedUserCard).block();
            insertedUserCard = null;
        }
        deleteEntities(template);
    }

    @Test
    void createUserCard() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the UserCard
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);
        var returnedUserCardDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(UserCardDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the UserCard in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedUserCard = userCardMapper.toEntity(returnedUserCardDTO);
        assertUserCardUpdatableFieldsEquals(returnedUserCard, getPersistedUserCard(returnedUserCard));

        insertedUserCard = returnedUserCard;
    }

    @Test
    void createUserCardWithExistingId() throws Exception {
        // Create the UserCard with an existing ID
        userCard.setId(1L);
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkUserKeyIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        userCard.setUserKey(null);

        // Create the UserCard, which fails.
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllUserCards() {
        // Initialize the database
        insertedUserCard = userCardRepository.save(userCard).block();

        // Get all the userCardList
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
            .value(hasItem(userCard.getId().intValue()))
            .jsonPath("$.[*].userKey")
            .value(hasItem(DEFAULT_USER_KEY))
            .jsonPath("$.[*].label")
            .value(hasItem(DEFAULT_LABEL));
    }

    @Test
    void getUserCard() {
        // Initialize the database
        insertedUserCard = userCardRepository.save(userCard).block();

        // Get the userCard
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, userCard.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(userCard.getId().intValue()))
            .jsonPath("$.userKey")
            .value(is(DEFAULT_USER_KEY))
            .jsonPath("$.label")
            .value(is(DEFAULT_LABEL));
    }

    @Test
    void getNonExistingUserCard() {
        // Get the userCard
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingUserCard() throws Exception {
        // Initialize the database
        insertedUserCard = userCardRepository.save(userCard).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the userCard
        UserCard updatedUserCard = userCardRepository.findById(userCard.getId()).block();
        updatedUserCard.userKey(UPDATED_USER_KEY).label(UPDATED_LABEL);
        UserCardDTO userCardDTO = userCardMapper.toDto(updatedUserCard);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, userCardDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedUserCardToMatchAllProperties(updatedUserCard);
    }

    @Test
    void putNonExistingUserCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        userCard.setId(longCount.incrementAndGet());

        // Create the UserCard
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, userCardDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchUserCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        userCard.setId(longCount.incrementAndGet());

        // Create the UserCard
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamUserCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        userCard.setId(longCount.incrementAndGet());

        // Create the UserCard
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateUserCardWithPatch() throws Exception {
        // Initialize the database
        insertedUserCard = userCardRepository.save(userCard).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the userCard using partial update
        UserCard partialUpdatedUserCard = new UserCard();
        partialUpdatedUserCard.setId(userCard.getId());

        partialUpdatedUserCard.userKey(UPDATED_USER_KEY).label(UPDATED_LABEL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedUserCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedUserCard))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the UserCard in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertUserCardUpdatableFieldsEquals(createUpdateProxyForBean(partialUpdatedUserCard, userCard), getPersistedUserCard(userCard));
    }

    @Test
    void fullUpdateUserCardWithPatch() throws Exception {
        // Initialize the database
        insertedUserCard = userCardRepository.save(userCard).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the userCard using partial update
        UserCard partialUpdatedUserCard = new UserCard();
        partialUpdatedUserCard.setId(userCard.getId());

        partialUpdatedUserCard.userKey(UPDATED_USER_KEY).label(UPDATED_LABEL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedUserCard.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedUserCard))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the UserCard in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertUserCardUpdatableFieldsEquals(partialUpdatedUserCard, getPersistedUserCard(partialUpdatedUserCard));
    }

    @Test
    void patchNonExistingUserCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        userCard.setId(longCount.incrementAndGet());

        // Create the UserCard
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, userCardDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchUserCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        userCard.setId(longCount.incrementAndGet());

        // Create the UserCard
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamUserCard() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        userCard.setId(longCount.incrementAndGet());

        // Create the UserCard
        UserCardDTO userCardDTO = userCardMapper.toDto(userCard);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(userCardDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the UserCard in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteUserCard() {
        // Initialize the database
        insertedUserCard = userCardRepository.save(userCard).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the userCard
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, userCard.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return userCardRepository.count().block();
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

    protected UserCard getPersistedUserCard(UserCard userCard) {
        return userCardRepository.findById(userCard.getId()).block();
    }

    protected void assertPersistedUserCardToMatchAllProperties(UserCard expectedUserCard) {
        // Test fails because reactive api returns an empty object instead of null
        // assertUserCardAllPropertiesEquals(expectedUserCard, getPersistedUserCard(expectedUserCard));
        assertUserCardUpdatableFieldsEquals(expectedUserCard, getPersistedUserCard(expectedUserCard));
    }

    protected void assertPersistedUserCardToMatchUpdatableProperties(UserCard expectedUserCard) {
        // Test fails because reactive api returns an empty object instead of null
        // assertUserCardAllUpdatablePropertiesEquals(expectedUserCard, getPersistedUserCard(expectedUserCard));
        assertUserCardUpdatableFieldsEquals(expectedUserCard, getPersistedUserCard(expectedUserCard));
    }
}
