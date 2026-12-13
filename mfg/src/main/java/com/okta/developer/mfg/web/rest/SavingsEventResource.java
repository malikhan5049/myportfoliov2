package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.SavingsEventRepository;
import com.okta.developer.mfg.service.SavingsEventService;
import com.okta.developer.mfg.service.dto.SavingsEventDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.SavingsEvent}.
 */
@RestController
@RequestMapping("/api/savings-events")
public class SavingsEventResource {

    private static final Logger LOG = LoggerFactory.getLogger(SavingsEventResource.class);

    private static final String ENTITY_NAME = "mfgSavingsEvent";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final SavingsEventService savingsEventService;

    private final SavingsEventRepository savingsEventRepository;

    public SavingsEventResource(SavingsEventService savingsEventService, SavingsEventRepository savingsEventRepository) {
        this.savingsEventService = savingsEventService;
        this.savingsEventRepository = savingsEventRepository;
    }

    /**
     * {@code POST  /savings-events} : Create a new savingsEvent.
     *
     * @param savingsEventDTO the savingsEventDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new savingsEventDTO, or with status {@code 400 (Bad Request)} if the savingsEvent already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<SavingsEventDTO>> createSavingsEvent(@Valid @RequestBody SavingsEventDTO savingsEventDTO)
        throws URISyntaxException {
        LOG.debug("REST request to save SavingsEvent : {}", savingsEventDTO);
        if (savingsEventDTO.getId() != null) {
            throw new BadRequestAlertException("A new savingsEvent cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return savingsEventService.save(savingsEventDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/savings-events/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /savings-events/:id} : Updates an existing savingsEvent.
     *
     * @param id the id of the savingsEventDTO to save.
     * @param savingsEventDTO the savingsEventDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated savingsEventDTO,
     * or with status {@code 400 (Bad Request)} if the savingsEventDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the savingsEventDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<SavingsEventDTO>> updateSavingsEvent(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody SavingsEventDTO savingsEventDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update SavingsEvent : {}, {}", id, savingsEventDTO);
        if (savingsEventDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, savingsEventDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return savingsEventRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return savingsEventService
                .update(savingsEventDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /savings-events/:id} : Partial updates given fields of an existing savingsEvent, field will ignore if it is null
     *
     * @param id the id of the savingsEventDTO to save.
     * @param savingsEventDTO the savingsEventDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated savingsEventDTO,
     * or with status {@code 400 (Bad Request)} if the savingsEventDTO is not valid,
     * or with status {@code 404 (Not Found)} if the savingsEventDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the savingsEventDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<SavingsEventDTO>> partialUpdateSavingsEvent(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody SavingsEventDTO savingsEventDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update SavingsEvent : {}, {}", id, savingsEventDTO);
        if (savingsEventDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, savingsEventDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return savingsEventRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<SavingsEventDTO> result = savingsEventService.partialUpdate(savingsEventDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /savings-events} : get all the Savings Events.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Savings Events in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<SavingsEventDTO>>> getAllSavingsEvents(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of SavingsEvents");
        return savingsEventService
            .countAll()
            .zipWith(savingsEventService.findAll(pageable).collectList())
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
     * {@code GET  /savings-events/:id} : get the "id" savingsEvent.
     *
     * @param id the id of the savingsEventDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the savingsEventDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<SavingsEventDTO>> getSavingsEvent(@PathVariable("id") Long id) {
        LOG.debug("REST request to get SavingsEvent : {}", id);
        Mono<SavingsEventDTO> savingsEventDTO = savingsEventService.findOne(id);
        return ResponseUtil.wrapOrNotFound(savingsEventDTO);
    }

    /**
     * {@code DELETE  /savings-events/:id} : delete the "id" savingsEvent.
     *
     * @param id the id of the savingsEventDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteSavingsEvent(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete SavingsEvent : {}", id);
        return savingsEventService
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
