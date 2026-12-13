package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.BudgetEnvelopeRepository;
import com.okta.developer.mfg.service.BudgetEnvelopeService;
import com.okta.developer.mfg.service.dto.BudgetEnvelopeDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.BudgetEnvelope}.
 */
@RestController
@RequestMapping("/api/budget-envelopes")
public class BudgetEnvelopeResource {

    private static final Logger LOG = LoggerFactory.getLogger(BudgetEnvelopeResource.class);

    private static final String ENTITY_NAME = "mfgBudgetEnvelope";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final BudgetEnvelopeService budgetEnvelopeService;

    private final BudgetEnvelopeRepository budgetEnvelopeRepository;

    public BudgetEnvelopeResource(BudgetEnvelopeService budgetEnvelopeService, BudgetEnvelopeRepository budgetEnvelopeRepository) {
        this.budgetEnvelopeService = budgetEnvelopeService;
        this.budgetEnvelopeRepository = budgetEnvelopeRepository;
    }

    /**
     * {@code POST  /budget-envelopes} : Create a new budgetEnvelope.
     *
     * @param budgetEnvelopeDTO the budgetEnvelopeDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new budgetEnvelopeDTO, or with status {@code 400 (Bad Request)} if the budgetEnvelope already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<BudgetEnvelopeDTO>> createBudgetEnvelope(@Valid @RequestBody BudgetEnvelopeDTO budgetEnvelopeDTO)
        throws URISyntaxException {
        LOG.debug("REST request to save BudgetEnvelope : {}", budgetEnvelopeDTO);
        if (budgetEnvelopeDTO.getId() != null) {
            throw new BadRequestAlertException("A new budgetEnvelope cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return budgetEnvelopeService.save(budgetEnvelopeDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/budget-envelopes/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /budget-envelopes/:id} : Updates an existing budgetEnvelope.
     *
     * @param id the id of the budgetEnvelopeDTO to save.
     * @param budgetEnvelopeDTO the budgetEnvelopeDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated budgetEnvelopeDTO,
     * or with status {@code 400 (Bad Request)} if the budgetEnvelopeDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the budgetEnvelopeDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<BudgetEnvelopeDTO>> updateBudgetEnvelope(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody BudgetEnvelopeDTO budgetEnvelopeDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update BudgetEnvelope : {}, {}", id, budgetEnvelopeDTO);
        if (budgetEnvelopeDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, budgetEnvelopeDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return budgetEnvelopeRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return budgetEnvelopeService
                .update(budgetEnvelopeDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /budget-envelopes/:id} : Partial updates given fields of an existing budgetEnvelope, field will ignore if it is null
     *
     * @param id the id of the budgetEnvelopeDTO to save.
     * @param budgetEnvelopeDTO the budgetEnvelopeDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated budgetEnvelopeDTO,
     * or with status {@code 400 (Bad Request)} if the budgetEnvelopeDTO is not valid,
     * or with status {@code 404 (Not Found)} if the budgetEnvelopeDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the budgetEnvelopeDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<BudgetEnvelopeDTO>> partialUpdateBudgetEnvelope(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody BudgetEnvelopeDTO budgetEnvelopeDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update BudgetEnvelope : {}, {}", id, budgetEnvelopeDTO);
        if (budgetEnvelopeDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, budgetEnvelopeDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return budgetEnvelopeRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<BudgetEnvelopeDTO> result = budgetEnvelopeService.partialUpdate(budgetEnvelopeDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /budget-envelopes} : get all the Budget Envelopes.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Budget Envelopes in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<BudgetEnvelopeDTO>>> getAllBudgetEnvelopes(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of BudgetEnvelopes");
        return budgetEnvelopeService
            .countAll()
            .zipWith(budgetEnvelopeService.findAll(pageable).collectList())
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
     * {@code GET  /budget-envelopes/:id} : get the "id" budgetEnvelope.
     *
     * @param id the id of the budgetEnvelopeDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the budgetEnvelopeDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<BudgetEnvelopeDTO>> getBudgetEnvelope(@PathVariable("id") Long id) {
        LOG.debug("REST request to get BudgetEnvelope : {}", id);
        Mono<BudgetEnvelopeDTO> budgetEnvelopeDTO = budgetEnvelopeService.findOne(id);
        return ResponseUtil.wrapOrNotFound(budgetEnvelopeDTO);
    }

    /**
     * {@code DELETE  /budget-envelopes/:id} : delete the "id" budgetEnvelope.
     *
     * @param id the id of the budgetEnvelopeDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteBudgetEnvelope(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete BudgetEnvelope : {}", id);
        return budgetEnvelopeService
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
