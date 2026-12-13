package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.EligibilityRuleRepository;
import com.okta.developer.mfg.service.EligibilityRuleService;
import com.okta.developer.mfg.service.dto.EligibilityRuleDTO;
import com.okta.developer.mfg.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.ForwardedHeaderUtils;
import reactor.core.publisher.Mono;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.PaginationUtil;
import tech.jhipster.web.util.reactive.ResponseUtil;

/**
 * REST controller for managing {@link com.okta.developer.mfg.domain.EligibilityRule}.
 */
@RestController
@RequestMapping("/api/eligibility-rules")
public class EligibilityRuleResource {

    private static final Logger LOG = LoggerFactory.getLogger(EligibilityRuleResource.class);

    private static final String ENTITY_NAME = "mfgEligibilityRule";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final EligibilityRuleService eligibilityRuleService;

    private final EligibilityRuleRepository eligibilityRuleRepository;

    public EligibilityRuleResource(EligibilityRuleService eligibilityRuleService, EligibilityRuleRepository eligibilityRuleRepository) {
        this.eligibilityRuleService = eligibilityRuleService;
        this.eligibilityRuleRepository = eligibilityRuleRepository;
    }

    /**
     * {@code POST  /eligibility-rules} : Create a new eligibilityRule.
     *
     * @param eligibilityRuleDTO the eligibilityRuleDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new eligibilityRuleDTO, or with status {@code 400 (Bad Request)} if the eligibilityRule already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<EligibilityRuleDTO>> createEligibilityRule(@Valid @RequestBody EligibilityRuleDTO eligibilityRuleDTO)
        throws URISyntaxException {
        LOG.debug("REST request to save EligibilityRule : {}", eligibilityRuleDTO);
        if (eligibilityRuleDTO.getId() != null) {
            throw new BadRequestAlertException("A new eligibilityRule cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return eligibilityRuleService.save(eligibilityRuleDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/eligibility-rules/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /eligibility-rules/:id} : Updates an existing eligibilityRule.
     *
     * @param id the id of the eligibilityRuleDTO to save.
     * @param eligibilityRuleDTO the eligibilityRuleDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated eligibilityRuleDTO,
     * or with status {@code 400 (Bad Request)} if the eligibilityRuleDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the eligibilityRuleDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<EligibilityRuleDTO>> updateEligibilityRule(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody EligibilityRuleDTO eligibilityRuleDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update EligibilityRule : {}, {}", id, eligibilityRuleDTO);
        if (eligibilityRuleDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, eligibilityRuleDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return eligibilityRuleRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return eligibilityRuleService
                .update(eligibilityRuleDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /eligibility-rules/:id} : Partial updates given fields of an existing eligibilityRule, field will ignore if it is null
     *
     * @param id the id of the eligibilityRuleDTO to save.
     * @param eligibilityRuleDTO the eligibilityRuleDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated eligibilityRuleDTO,
     * or with status {@code 400 (Bad Request)} if the eligibilityRuleDTO is not valid,
     * or with status {@code 404 (Not Found)} if the eligibilityRuleDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the eligibilityRuleDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<EligibilityRuleDTO>> partialUpdateEligibilityRule(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody EligibilityRuleDTO eligibilityRuleDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update EligibilityRule : {}, {}", id, eligibilityRuleDTO);
        if (eligibilityRuleDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, eligibilityRuleDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return eligibilityRuleRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<EligibilityRuleDTO> result = eligibilityRuleService.partialUpdate(eligibilityRuleDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /eligibility-rules} : get all the Eligibility Rules.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Eligibility Rules in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<EligibilityRuleDTO>>> getAllEligibilityRules(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of EligibilityRules");
        return eligibilityRuleService
            .countAll()
            .zipWith(eligibilityRuleService.findAll(pageable).collectList())
            .map(countWithEntities ->
                ResponseEntity.ok()
                    .headers(
                        PaginationUtil.generatePaginationHttpHeaders(
                            ForwardedHeaderUtils.adaptFromForwardedHeaders(request.getURI(), request.getHeaders()),
                            new PageImpl<>(countWithEntities.getT2(), pageable, countWithEntities.getT1())
                        )
                    )
                    .body(countWithEntities.getT2())
            );
    }

    /**
     * {@code GET  /eligibility-rules/:id} : get the "id" eligibilityRule.
     *
     * @param id the id of the eligibilityRuleDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the eligibilityRuleDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<EligibilityRuleDTO>> getEligibilityRule(@PathVariable("id") Long id) {
        LOG.debug("REST request to get EligibilityRule : {}", id);
        Mono<EligibilityRuleDTO> eligibilityRuleDTO = eligibilityRuleService.findOne(id);
        return ResponseUtil.wrapOrNotFound(eligibilityRuleDTO);
    }

    /**
     * {@code DELETE  /eligibility-rules/:id} : delete the "id" eligibilityRule.
     *
     * @param id the id of the eligibilityRuleDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteEligibilityRule(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete EligibilityRule : {}", id);
        return eligibilityRuleService
            .delete(id)

            .then(
                Mono.just(
                    ResponseEntity.noContent()
                        .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
                        .build()
                )
            );
    }
}
