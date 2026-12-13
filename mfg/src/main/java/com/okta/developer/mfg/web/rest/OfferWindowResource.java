package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.OfferWindowRepository;
import com.okta.developer.mfg.service.OfferWindowService;
import com.okta.developer.mfg.service.dto.OfferWindowDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.OfferWindow}.
 */
@RestController
@RequestMapping("/api/offer-windows")
public class OfferWindowResource {

    private static final Logger LOG = LoggerFactory.getLogger(OfferWindowResource.class);

    private static final String ENTITY_NAME = "mfgOfferWindow";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final OfferWindowService offerWindowService;

    private final OfferWindowRepository offerWindowRepository;

    public OfferWindowResource(OfferWindowService offerWindowService, OfferWindowRepository offerWindowRepository) {
        this.offerWindowService = offerWindowService;
        this.offerWindowRepository = offerWindowRepository;
    }

    /**
     * {@code POST  /offer-windows} : Create a new offerWindow.
     *
     * @param offerWindowDTO the offerWindowDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new offerWindowDTO, or with status {@code 400 (Bad Request)} if the offerWindow already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<OfferWindowDTO>> createOfferWindow(@Valid @RequestBody OfferWindowDTO offerWindowDTO)
        throws URISyntaxException {
        LOG.debug("REST request to save OfferWindow : {}", offerWindowDTO);
        if (offerWindowDTO.getId() != null) {
            throw new BadRequestAlertException("A new offerWindow cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return offerWindowService.save(offerWindowDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/offer-windows/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /offer-windows/:id} : Updates an existing offerWindow.
     *
     * @param id the id of the offerWindowDTO to save.
     * @param offerWindowDTO the offerWindowDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated offerWindowDTO,
     * or with status {@code 400 (Bad Request)} if the offerWindowDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the offerWindowDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<OfferWindowDTO>> updateOfferWindow(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody OfferWindowDTO offerWindowDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update OfferWindow : {}, {}", id, offerWindowDTO);
        if (offerWindowDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, offerWindowDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return offerWindowRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return offerWindowService
                .update(offerWindowDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /offer-windows/:id} : Partial updates given fields of an existing offerWindow, field will ignore if it is null
     *
     * @param id the id of the offerWindowDTO to save.
     * @param offerWindowDTO the offerWindowDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated offerWindowDTO,
     * or with status {@code 400 (Bad Request)} if the offerWindowDTO is not valid,
     * or with status {@code 404 (Not Found)} if the offerWindowDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the offerWindowDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<OfferWindowDTO>> partialUpdateOfferWindow(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody OfferWindowDTO offerWindowDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update OfferWindow : {}, {}", id, offerWindowDTO);
        if (offerWindowDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, offerWindowDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return offerWindowRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<OfferWindowDTO> result = offerWindowService.partialUpdate(offerWindowDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /offer-windows} : get all the Offer Windows.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Offer Windows in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<OfferWindowDTO>>> getAllOfferWindows(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of OfferWindows");
        return offerWindowService
            .countAll()
            .zipWith(offerWindowService.findAll(pageable).collectList())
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
     * {@code GET  /offer-windows/:id} : get the "id" offerWindow.
     *
     * @param id the id of the offerWindowDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the offerWindowDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<OfferWindowDTO>> getOfferWindow(@PathVariable("id") Long id) {
        LOG.debug("REST request to get OfferWindow : {}", id);
        Mono<OfferWindowDTO> offerWindowDTO = offerWindowService.findOne(id);
        return ResponseUtil.wrapOrNotFound(offerWindowDTO);
    }

    /**
     * {@code DELETE  /offer-windows/:id} : delete the "id" offerWindow.
     *
     * @param id the id of the offerWindowDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteOfferWindow(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete OfferWindow : {}", id);
        return offerWindowService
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
