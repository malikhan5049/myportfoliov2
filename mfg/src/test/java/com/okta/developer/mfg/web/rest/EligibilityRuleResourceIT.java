package com.okta.developer.mfg.web.rest;

import static com.okta.developer.mfg.domain.EligibilityRuleAsserts.*;
import static com.okta.developer.mfg.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.csrf;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.domain.EligibilityRule;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.repository.EligibilityRuleRepository;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import com.okta.developer.mfg.service.dto.EligibilityRuleDTO;
import com.okta.developer.mfg.service.mapper.EligibilityRuleMapper;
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
 * Integration tests for the {@link EligibilityRuleResource} REST controller.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class EligibilityRuleResourceIT {

    private static final EligibilityKind DEFAULT_KIND = EligibilityKind.NONE;
    private static final EligibilityKind UPDATED_KIND = EligibilityKind.CARD;

    private static final String DEFAULT_TEXT_EN = "AAAAAAAAAA";
    private static final String UPDATED_TEXT_EN = "BBBBBBBBBB";

    private static final String DEFAULT_TEXT_AR = "AAAAAAAAAA";
    private static final String UPDATED_TEXT_AR = "BBBBBBBBBB";

    private static final String ENTITY_API_URL = "/api/eligibility-rules";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private EligibilityRuleRepository eligibilityRuleRepository;

    @Autowired
    private EligibilityRuleMapper eligibilityRuleMapper;

    @Autowired
    private R2dbcEntityTemplate template;

    @Autowired
    private WebTestClient webTestClient;

    private EligibilityRule eligibilityRule;

    private EligibilityRule insertedEligibilityRule;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static EligibilityRule createEntity(R2dbcEntityTemplate template) {
        EligibilityRule eligibilityRule = new EligibilityRule().kind(DEFAULT_KIND).textEn(DEFAULT_TEXT_EN).textAr(DEFAULT_TEXT_AR);
        // Add required entity
        Offer offer;
        offer = template.insert(OfferResourceIT.createEntity(template)).block();
        eligibilityRule.setOffer(offer);
        return eligibilityRule;
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static EligibilityRule createUpdatedEntity(R2dbcEntityTemplate template) {
        EligibilityRule updatedEligibilityRule = new EligibilityRule().kind(UPDATED_KIND).textEn(UPDATED_TEXT_EN).textAr(UPDATED_TEXT_AR);
        // Add required entity
        Offer offer;
        offer = template.insert(OfferResourceIT.createUpdatedEntity(template)).block();
        updatedEligibilityRule.setOffer(offer);
        return updatedEligibilityRule;
    }

    public static void deleteEntities(R2dbcEntityTemplate template) {
        try {
            template.delete(EligibilityRule.class).all().block();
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
        eligibilityRule = createEntity(template);
    }

    @AfterEach
    void cleanup() {
        if (insertedEligibilityRule != null) {
            eligibilityRuleRepository.delete(insertedEligibilityRule).block();
            insertedEligibilityRule = null;
        }
        deleteEntities(template);
    }

    @Test
    void createEligibilityRule() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the EligibilityRule
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);
        var returnedEligibilityRuleDTO = webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(EligibilityRuleDTO.class)
            .returnResult()
            .getResponseBody();

        // Validate the EligibilityRule in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        var returnedEligibilityRule = eligibilityRuleMapper.toEntity(returnedEligibilityRuleDTO);
        assertEligibilityRuleUpdatableFieldsEquals(returnedEligibilityRule, getPersistedEligibilityRule(returnedEligibilityRule));

        insertedEligibilityRule = returnedEligibilityRule;
    }

    @Test
    void createEligibilityRuleWithExistingId() throws Exception {
        // Create the EligibilityRule with an existing ID
        eligibilityRule.setId(1L);
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    void checkKindIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        eligibilityRule.setKind(null);

        // Create the EligibilityRule, which fails.
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        webTestClient
            .post()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    void getAllEligibilityRules() {
        // Initialize the database
        insertedEligibilityRule = eligibilityRuleRepository.save(eligibilityRule).block();

        // Get all the eligibilityRuleList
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
            .value(hasItem(eligibilityRule.getId().intValue()))
            .jsonPath("$.[*].kind")
            .value(hasItem(DEFAULT_KIND.toString()))
            .jsonPath("$.[*].textEn")
            .value(hasItem(DEFAULT_TEXT_EN))
            .jsonPath("$.[*].textAr")
            .value(hasItem(DEFAULT_TEXT_AR));
    }

    @Test
    void getEligibilityRule() {
        // Initialize the database
        insertedEligibilityRule = eligibilityRuleRepository.save(eligibilityRule).block();

        // Get the eligibilityRule
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, eligibilityRule.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentType(MediaType.APPLICATION_JSON)
            .expectBody()
            .jsonPath("$.id")
            .value(is(eligibilityRule.getId().intValue()))
            .jsonPath("$.kind")
            .value(is(DEFAULT_KIND.toString()))
            .jsonPath("$.textEn")
            .value(is(DEFAULT_TEXT_EN))
            .jsonPath("$.textAr")
            .value(is(DEFAULT_TEXT_AR));
    }

    @Test
    void getNonExistingEligibilityRule() {
        // Get the eligibilityRule
        webTestClient
            .get()
            .uri(ENTITY_API_URL_ID, Long.MAX_VALUE)
            .accept(MediaType.APPLICATION_PROBLEM_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    @Test
    void putExistingEligibilityRule() throws Exception {
        // Initialize the database
        insertedEligibilityRule = eligibilityRuleRepository.save(eligibilityRule).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the eligibilityRule
        EligibilityRule updatedEligibilityRule = eligibilityRuleRepository.findById(eligibilityRule.getId()).block();
        updatedEligibilityRule.kind(UPDATED_KIND).textEn(UPDATED_TEXT_EN).textAr(UPDATED_TEXT_AR);
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(updatedEligibilityRule);

        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, eligibilityRuleDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedEligibilityRuleToMatchAllProperties(updatedEligibilityRule);
    }

    @Test
    void putNonExistingEligibilityRule() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        eligibilityRule.setId(longCount.incrementAndGet());

        // Create the EligibilityRule
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, eligibilityRuleDTO.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithIdMismatchEligibilityRule() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        eligibilityRule.setId(longCount.incrementAndGet());

        // Create the EligibilityRule
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void putWithMissingIdPathParamEligibilityRule() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        eligibilityRule.setId(longCount.incrementAndGet());

        // Create the EligibilityRule
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .put()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void partialUpdateEligibilityRuleWithPatch() throws Exception {
        // Initialize the database
        insertedEligibilityRule = eligibilityRuleRepository.save(eligibilityRule).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the eligibilityRule using partial update
        EligibilityRule partialUpdatedEligibilityRule = new EligibilityRule();
        partialUpdatedEligibilityRule.setId(eligibilityRule.getId());

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedEligibilityRule.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedEligibilityRule))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the EligibilityRule in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertEligibilityRuleUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedEligibilityRule, eligibilityRule),
            getPersistedEligibilityRule(eligibilityRule)
        );
    }

    @Test
    void fullUpdateEligibilityRuleWithPatch() throws Exception {
        // Initialize the database
        insertedEligibilityRule = eligibilityRuleRepository.save(eligibilityRule).block();

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the eligibilityRule using partial update
        EligibilityRule partialUpdatedEligibilityRule = new EligibilityRule();
        partialUpdatedEligibilityRule.setId(eligibilityRule.getId());

        partialUpdatedEligibilityRule.kind(UPDATED_KIND).textEn(UPDATED_TEXT_EN).textAr(UPDATED_TEXT_AR);

        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, partialUpdatedEligibilityRule.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(partialUpdatedEligibilityRule))
            .exchange()
            .expectStatus()
            .isOk();

        // Validate the EligibilityRule in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertEligibilityRuleUpdatableFieldsEquals(
            partialUpdatedEligibilityRule,
            getPersistedEligibilityRule(partialUpdatedEligibilityRule)
        );
    }

    @Test
    void patchNonExistingEligibilityRule() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        eligibilityRule.setId(longCount.incrementAndGet());

        // Create the EligibilityRule
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, eligibilityRuleDTO.getId())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithIdMismatchEligibilityRule() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        eligibilityRule.setId(longCount.incrementAndGet());

        // Create the EligibilityRule
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL_ID, longCount.incrementAndGet())
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isBadRequest();

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void patchWithMissingIdPathParamEligibilityRule() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        eligibilityRule.setId(longCount.incrementAndGet());

        // Create the EligibilityRule
        EligibilityRuleDTO eligibilityRuleDTO = eligibilityRuleMapper.toDto(eligibilityRule);

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        webTestClient
            .patch()
            .uri(ENTITY_API_URL)
            .contentType(MediaType.valueOf("application/merge-patch+json"))
            .bodyValue(om.writeValueAsBytes(eligibilityRuleDTO))
            .exchange()
            .expectStatus()
            .isEqualTo(405);

        // Validate the EligibilityRule in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    void deleteEligibilityRule() {
        // Initialize the database
        insertedEligibilityRule = eligibilityRuleRepository.save(eligibilityRule).block();

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the eligibilityRule
        webTestClient
            .delete()
            .uri(ENTITY_API_URL_ID, eligibilityRule.getId())
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNoContent();

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return eligibilityRuleRepository.count().block();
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

    protected EligibilityRule getPersistedEligibilityRule(EligibilityRule eligibilityRule) {
        return eligibilityRuleRepository.findById(eligibilityRule.getId()).block();
    }

    protected void assertPersistedEligibilityRuleToMatchAllProperties(EligibilityRule expectedEligibilityRule) {
        // Test fails because reactive api returns an empty object instead of null
        // assertEligibilityRuleAllPropertiesEquals(expectedEligibilityRule, getPersistedEligibilityRule(expectedEligibilityRule));
        assertEligibilityRuleUpdatableFieldsEquals(expectedEligibilityRule, getPersistedEligibilityRule(expectedEligibilityRule));
    }

    protected void assertPersistedEligibilityRuleToMatchUpdatableProperties(EligibilityRule expectedEligibilityRule) {
        // Test fails because reactive api returns an empty object instead of null
        // assertEligibilityRuleAllUpdatablePropertiesEquals(expectedEligibilityRule, getPersistedEligibilityRule(expectedEligibilityRule));
        assertEligibilityRuleUpdatableFieldsEquals(expectedEligibilityRule, getPersistedEligibilityRule(expectedEligibilityRule));
    }
}
