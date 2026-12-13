package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.PreferenceSignalRepository;
import com.okta.developer.mfg.service.PreferenceSignalService;
import com.okta.developer.mfg.service.dto.PreferenceSignalDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.PreferenceSignal}.
 */
@RestController
@RequestMapping("/api/preference-signals")
public class PreferenceSignalResource {

    private static final Logger LOG = LoggerFactory.getLogger(PreferenceSignalResource.class);

    private static final String ENTITY_NAME = "mfgPreferenceSignal";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final PreferenceSignalService preferenceSignalService;

    private final PreferenceSignalRepository preferenceSignalRepository;

    public PreferenceSignalResource(
        PreferenceSignalService preferenceSignalService,
        PreferenceSignalRepository preferenceSignalRepository
    ) {
        this.preferenceSignalService = preferenceSignalService;
        this.preferenceSignalRepository = preferenceSignalRepository;
    }

    /**
     * {@code POST  /preference-signals} : Create a new preferenceSignal.
     *
     * @param preferenceSignalDTO the preferenceSignalDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new preferenceSignalDTO, or with status {@code 400 (Bad Request)} if the preferenceSignal already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<PreferenceSignalDTO>> createPreferenceSignal(@Valid @RequestBody PreferenceSignalDTO preferenceSignalDTO)
        throws URISyntaxException {
        LOG.debug("REST request to save PreferenceSignal : {}", preferenceSignalDTO);
        if (preferenceSignalDTO.getId() != null) {
            throw new BadRequestAlertException("A new preferenceSignal cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return preferenceSignalService.save(preferenceSignalDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/preference-signals/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /preference-signals/:id} : Updates an existing preferenceSignal.
     *
     * @param id the id of the preferenceSignalDTO to save.
     * @param preferenceSignalDTO the preferenceSignalDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated preferenceSignalDTO,
     * or with status {@code 400 (Bad Request)} if the preferenceSignalDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the preferenceSignalDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<PreferenceSignalDTO>> updatePreferenceSignal(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody PreferenceSignalDTO preferenceSignalDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update PreferenceSignal : {}, {}", id, preferenceSignalDTO);
        if (preferenceSignalDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, preferenceSignalDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return preferenceSignalRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return preferenceSignalService
                .update(preferenceSignalDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /preference-signals/:id} : Partial updates given fields of an existing preferenceSignal, field will ignore if it is null
     *
     * @param id the id of the preferenceSignalDTO to save.
     * @param preferenceSignalDTO the preferenceSignalDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated preferenceSignalDTO,
     * or with status {@code 400 (Bad Request)} if the preferenceSignalDTO is not valid,
     * or with status {@code 404 (Not Found)} if the preferenceSignalDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the preferenceSignalDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<PreferenceSignalDTO>> partialUpdatePreferenceSignal(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody PreferenceSignalDTO preferenceSignalDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update PreferenceSignal : {}, {}", id, preferenceSignalDTO);
        if (preferenceSignalDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, preferenceSignalDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return preferenceSignalRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<PreferenceSignalDTO> result = preferenceSignalService.partialUpdate(preferenceSignalDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /preference-signals} : get all the Preference Signals.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Preference Signals in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<PreferenceSignalDTO>>> getAllPreferenceSignals(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of PreferenceSignals");
        return preferenceSignalService
            .countAll()
            .zipWith(preferenceSignalService.findAll(pageable).collectList())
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
     * {@code GET  /preference-signals/:id} : get the "id" preferenceSignal.
     *
     * @param id the id of the preferenceSignalDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the preferenceSignalDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<PreferenceSignalDTO>> getPreferenceSignal(@PathVariable("id") Long id) {
        LOG.debug("REST request to get PreferenceSignal : {}", id);
        Mono<PreferenceSignalDTO> preferenceSignalDTO = preferenceSignalService.findOne(id);
        return ResponseUtil.wrapOrNotFound(preferenceSignalDTO);
    }

    /**
     * {@code DELETE  /preference-signals/:id} : delete the "id" preferenceSignal.
     *
     * @param id the id of the preferenceSignalDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deletePreferenceSignal(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete PreferenceSignal : {}", id);
        return preferenceSignalService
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
