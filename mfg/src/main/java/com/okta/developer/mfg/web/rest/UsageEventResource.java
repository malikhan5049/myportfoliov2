package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.UsageEventRepository;
import com.okta.developer.mfg.service.UsageEventService;
import com.okta.developer.mfg.service.dto.UsageEventDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.UsageEvent}.
 */
@RestController
@RequestMapping("/api/usage-events")
public class UsageEventResource {

    private static final Logger LOG = LoggerFactory.getLogger(UsageEventResource.class);

    private static final String ENTITY_NAME = "mfgUsageEvent";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final UsageEventService usageEventService;

    private final UsageEventRepository usageEventRepository;

    public UsageEventResource(UsageEventService usageEventService, UsageEventRepository usageEventRepository) {
        this.usageEventService = usageEventService;
        this.usageEventRepository = usageEventRepository;
    }

    /**
     * {@code POST  /usage-events} : Create a new usageEvent.
     *
     * @param usageEventDTO the usageEventDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new usageEventDTO, or with status {@code 400 (Bad Request)} if the usageEvent already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<UsageEventDTO>> createUsageEvent(@Valid @RequestBody UsageEventDTO usageEventDTO) throws URISyntaxException {
        LOG.debug("REST request to save UsageEvent : {}", usageEventDTO);
        if (usageEventDTO.getId() != null) {
            throw new BadRequestAlertException("A new usageEvent cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return usageEventService.save(usageEventDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/usage-events/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /usage-events/:id} : Updates an existing usageEvent.
     *
     * @param id the id of the usageEventDTO to save.
     * @param usageEventDTO the usageEventDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated usageEventDTO,
     * or with status {@code 400 (Bad Request)} if the usageEventDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the usageEventDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<UsageEventDTO>> updateUsageEvent(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody UsageEventDTO usageEventDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update UsageEvent : {}, {}", id, usageEventDTO);
        if (usageEventDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, usageEventDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return usageEventRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return usageEventService
                .update(usageEventDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /usage-events/:id} : Partial updates given fields of an existing usageEvent, field will ignore if it is null
     *
     * @param id the id of the usageEventDTO to save.
     * @param usageEventDTO the usageEventDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated usageEventDTO,
     * or with status {@code 400 (Bad Request)} if the usageEventDTO is not valid,
     * or with status {@code 404 (Not Found)} if the usageEventDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the usageEventDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<UsageEventDTO>> partialUpdateUsageEvent(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody UsageEventDTO usageEventDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update UsageEvent : {}, {}", id, usageEventDTO);
        if (usageEventDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, usageEventDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return usageEventRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<UsageEventDTO> result = usageEventService.partialUpdate(usageEventDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /usage-events} : get all the Usage Events.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Usage Events in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<UsageEventDTO>>> getAllUsageEvents(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of UsageEvents");
        return usageEventService
            .countAll()
            .zipWith(usageEventService.findAll(pageable).collectList())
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
     * {@code GET  /usage-events/:id} : get the "id" usageEvent.
     *
     * @param id the id of the usageEventDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the usageEventDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<UsageEventDTO>> getUsageEvent(@PathVariable("id") Long id) {
        LOG.debug("REST request to get UsageEvent : {}", id);
        Mono<UsageEventDTO> usageEventDTO = usageEventService.findOne(id);
        return ResponseUtil.wrapOrNotFound(usageEventDTO);
    }

    /**
     * {@code DELETE  /usage-events/:id} : delete the "id" usageEvent.
     *
     * @param id the id of the usageEventDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteUsageEvent(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete UsageEvent : {}", id);
        return usageEventService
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
