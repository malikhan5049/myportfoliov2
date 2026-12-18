package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.MembershipProgrammeAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static com.okta.developer.mfg.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.MembershipProgramme;
import com.okta.developer.mfg.repository.MembershipProgrammeRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.MembershipProgrammeDTO;
import com.okta.developer.mfg.service.mapper.MembershipProgrammeMapper;
import java.math.BigDecimal;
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
 * Integration tests for the {@link MembershipProgrammeResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class MembershipProgrammeResourceIT {

    private static final String DEFAULT_NAME = "AAAAAAAAAA";
    private static final String UPDATED_NAME = "BBBBBBBBBB";

    private static final BigDecimal DEFAULT_PRICE = new BigDecimal(1);
    private static final BigDecimal UPDATED_PRICE = new BigDecimal(2);

    private static final String DEFAULT_RENEWAL_PERIOD = "AAAAAAAAAA";
    private static final String UPDATED_RENEWAL_PERIOD = "BBBBBBBBBB";

    private static final String DEFAULT_AFFILIATE_URL = "AAAAAAAAAA";
    private static final String UPDATED_AFFILIATE_URL = "BBBBBBBBBB";

    private static final String ENTITY_API_URL = "/api/membership-programmes";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private MembershipProgrammeRepository membershipProgrammeRepository;

    @Autowired
    private MembershipProgrammeMapper membershipProgrammeMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private MembershipProgramme membershipProgramme;

    private MembershipProgramme insertedMembershipProgramme;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static MembershipProgramme createEntity() {
        return new MembershipProgramme()
            .name(DEFAULT_NAME)
            .price(DEFAULT_PRICE)
            .renewalPeriod(DEFAULT_RENEWAL_PERIOD)
            .affiliateUrl(DEFAULT_AFFILIATE_URL);
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static MembershipProgramme createUpdatedEntity() {
        return new MembershipProgramme()
            .name(UPDATED_NAME)
            .price(UPDATED_PRICE)
            .renewalPeriod(UPDATED_RENEWAL_PERIOD)
            .affiliateUrl(UPDATED_AFFILIATE_URL);
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(MembershipProgramme.class).all().block();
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
        membershipProgramme = createEntity();
    }

    @AfterEach
    void cleanup() {
        if (insertedMembershipProgramme != null) {
            membershipProgrammeRepository.delete(insertedMembershipProgramme).block();
            insertedMembershipProgramme = null;
        }
        deleteEntities(template);
    }

    @Test
    void createMembershipProgramme() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the MembershipProgramme
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);
        var returnedMembershipProgrammeDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(MembershipProgrammeDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the MembershipProgramme in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedMembershipProgramme = membershipProgrammeMapper.toEntity(returnedMembershipProgrammeDTO);
        assertMembershipProgrammeUpdatableFieldsEquals(
            returnedMembershipProgramme,
            getPersistedMembershipProgramme(returnedMembershipProgramme)
        );

        insertedMembershipProgramme = returnedMembershipProgramme;
    }

    @Test
    void createMembershipProgrammeWithExistingId() throws Exception {
        // Create the MembershipProgramme with an existing ID
        membershipProgramme.setId(1L);
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkNameIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        membershipProgramme.setName(null);

        // Create the MembershipProgramme, which fails.
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllMembershipProgrammes() {
        // Initialize the database
        insertedMembershipProgramme = membershipProgrammeRepository.save(membershipProgramme).block();

        // Get all the membershipProgrammeList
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
            .value(hasItem(membershipProgramme.getId().intValue()))
            .jsonPath("$.[*].name")
            .value(hasItem(DEFAULT_NAME))
            .jsonPath("$.[*].price")
            .value(hasItem(sameNumber(DEFAULT_PRICE)))
            .jsonPath("$.[*].renewalPeriod")
            .value(hasItem(DEFAULT_RENEWAL_PERIOD))
            .jsonPath("$.[*].affiliateUrl")
            .value(hasItem(DEFAULT_AFFILIATE_URL));
    }

    @Test
    void getMembershipProgramme() {
        // Initialize the database
        insertedMembershipProgramme = membershipProgrammeRepository.save(membershipProgramme).block();

        // Get the membershipProgramme
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, membershipProgramme.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(membershipProgramme.getId().intValue()))
            .jsonPath("$.name")
            .value(is(DEFAULT_NAME))
            .jsonPath("$.price")
            .value(is(sameNumber(DEFAULT_PRICE)))
            .jsonPath("$.renewalPeriod")
            .value(is(DEFAULT_RENEWAL_PERIOD))
            .jsonPath("$.affiliateUrl")
            .value(is(DEFAULT_AFFILIATE_URL));
    }

    @Test
    void getNonExistingMembershipProgramme() {
        // Get the membershipProgramme
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingMembershipProgramme() throws Exception {
        // Initialize the database
        insertedMembershipProgramme = membershipProgrammeRepository.save(membershipProgramme).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the membershipProgramme
        MembershipProgramme updatedMembershipProgramme = membershipProgrammeRepository.findById(membershipProgramme.getId()).block();
        updatedMembershipProgramme
            .name(UPDATED_NAME)
            .price(UPDATED_PRICE)
            .renewalPeriod(UPDATED_RENEWAL_PERIOD)
            .affiliateUrl(UPDATED_AFFILIATE_URL);
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(updatedMembershipProgramme);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, membershipProgrammeDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedMembershipProgrammeToMatchAllProperties(updatedMembershipProgramme);
    }

    @Test
    void putNonExistingMembershipProgramme() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        membershipProgramme.setId(longCount.incrementAndGet());

        // Create the MembershipProgramme
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, membershipProgrammeDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchMembershipProgramme() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        membershipProgramme.setId(longCount.incrementAndGet());

        // Create the MembershipProgramme
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamMembershipProgramme() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        membershipProgramme.setId(longCount.incrementAndGet());

        // Create the MembershipProgramme
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateMembershipProgrammeWithPatch() throws Exception {
        // Initialize the database
        insertedMembershipProgramme = membershipProgrammeRepository.save(membershipProgramme).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the membershipProgramme using partial update
        MembershipProgramme partialUpdatedMembershipProgramme = new MembershipProgramme();
        partialUpdatedMembershipProgramme.setId(membershipProgramme.getId());

        partialUpdatedMembershipProgramme.price(UPDATED_PRICE).renewalPeriod(UPDATED_RENEWAL_PERIOD).affiliateUrl(UPDATED_AFFILIATE_URL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedMembershipProgramme.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedMembershipProgramme))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the MembershipProgramme in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertMembershipProgrammeUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedMembershipProgramme, membershipProgramme),
            getPersistedMembershipProgramme(membershipProgramme)
        );
    }

    @Test
    void fullUpdateMembershipProgrammeWithPatch() throws Exception {
        // Initialize the database
        insertedMembershipProgramme = membershipProgrammeRepository.save(membershipProgramme).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the membershipProgramme using partial update
        MembershipProgramme partialUpdatedMembershipProgramme = new MembershipProgramme();
        partialUpdatedMembershipProgramme.setId(membershipProgramme.getId());

        partialUpdatedMembershipProgramme
            .name(UPDATED_NAME)
            .price(UPDATED_PRICE)
            .renewalPeriod(UPDATED_RENEWAL_PERIOD)
            .affiliateUrl(UPDATED_AFFILIATE_URL);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedMembershipProgramme.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedMembershipProgramme))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the MembershipProgramme in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertMembershipProgrammeUpdatableFieldsEquals(
            partialUpdatedMembershipProgramme,
            getPersistedMembershipProgramme(partialUpdatedMembershipProgramme)
        );
    }

    @Test
    void patchNonExistingMembershipProgramme() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        membershipProgramme.setId(longCount.incrementAndGet());

        // Create the MembershipProgramme
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, membershipProgrammeDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchMembershipProgramme() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        membershipProgramme.setId(longCount.incrementAndGet());

        // Create the MembershipProgramme
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamMembershipProgramme() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        membershipProgramme.setId(longCount.incrementAndGet());

        // Create the MembershipProgramme
        MembershipProgrammeDTO membershipProgrammeDTO = membershipProgrammeMapper.toDto(membershipProgramme);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(membershipProgrammeDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the MembershipProgramme in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteMembershipProgramme() {
        // Initialize the database
        insertedMembershipProgramme = membershipProgrammeRepository.save(membershipProgramme).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the membershipProgramme
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, membershipProgramme.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return membershipProgrammeRepository.count().block();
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

    protected MembershipProgramme getPersistedMembershipProgramme(MembershipProgramme membershipProgramme) {
        return membershipProgrammeRepository.findById(membershipProgramme.getId()).block();
    }

    protected void assertPersistedMembershipProgrammeToMatchAllProperties(MembershipProgramme expectedMembershipProgramme) {
        // Test fails because reactive api returns an empty object instead of null
        // assertMembershipProgrammeAllPropertiesEquals(expectedMembershipProgramme, getPersistedMembershipProgramme(expectedMembershipProgramme));
        assertMembershipProgrammeUpdatableFieldsEquals(
            expectedMembershipProgramme,
            getPersistedMembershipProgramme(expectedMembershipProgramme)
        );
    }

    protected void assertPersistedMembershipProgrammeToMatchUpdatableProperties(MembershipProgramme expectedMembershipProgramme) {
        // Test fails because reactive api returns an empty object instead of null
        // assertMembershipProgrammeAllUpdatablePropertiesEquals(expectedMembershipProgramme, getPersistedMembershipProgramme(expectedMembershipProgramme));
        assertMembershipProgrammeUpdatableFieldsEquals(
            expectedMembershipProgramme,
            getPersistedMembershipProgramme(expectedMembershipProgramme)
        );
    }
}
