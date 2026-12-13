package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.service.SaleSeasonService;
import com.okta.developer.mfg.service.dto.SaleSeasonDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.SaleSeason}.
 */
@RestController
@RequestMapping("/api/sale-seasons")
public class SaleSeasonResource {

    private static final Logger LOG = LoggerFactory.getLogger(SaleSeasonResource.class);

    private static final String ENTITY_NAME = "mfgSaleSeason";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final SaleSeasonService saleSeasonService;

    private final SaleSeasonRepository saleSeasonRepository;

    public SaleSeasonResource(SaleSeasonService saleSeasonService, SaleSeasonRepository saleSeasonRepository) {
        this.saleSeasonService = saleSeasonService;
        this.saleSeasonRepository = saleSeasonRepository;
    }

    /**
     * {@code POST  /sale-seasons} : Create a new saleSeason.
     *
     * @param saleSeasonDTO the saleSeasonDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new saleSeasonDTO, or with status {@code 400 (Bad Request)} if the saleSeason already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<SaleSeasonDTO>> createSaleSeason(@Valid @RequestBody SaleSeasonDTO saleSeasonDTO) throws URISyntaxException {
        LOG.debug("REST request to save SaleSeason : {}", saleSeasonDTO);
        if (saleSeasonDTO.getId() != null) {
            throw new BadRequestAlertException("A new saleSeason cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return saleSeasonService.save(saleSeasonDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/sale-seasons/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /sale-seasons/:id} : Updates an existing saleSeason.
     *
     * @param id the id of the saleSeasonDTO to save.
     * @param saleSeasonDTO the saleSeasonDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated saleSeasonDTO,
     * or with status {@code 400 (Bad Request)} if the saleSeasonDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the saleSeasonDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<SaleSeasonDTO>> updateSaleSeason(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody SaleSeasonDTO saleSeasonDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update SaleSeason : {}, {}", id, saleSeasonDTO);
        if (saleSeasonDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, saleSeasonDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return saleSeasonRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return saleSeasonService
                .update(saleSeasonDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /sale-seasons/:id} : Partial updates given fields of an existing saleSeason, field will ignore if it is null
     *
     * @param id the id of the saleSeasonDTO to save.
     * @param saleSeasonDTO the saleSeasonDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated saleSeasonDTO,
     * or with status {@code 400 (Bad Request)} if the saleSeasonDTO is not valid,
     * or with status {@code 404 (Not Found)} if the saleSeasonDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the saleSeasonDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<SaleSeasonDTO>> partialUpdateSaleSeason(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody SaleSeasonDTO saleSeasonDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update SaleSeason : {}, {}", id, saleSeasonDTO);
        if (saleSeasonDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, saleSeasonDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return saleSeasonRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<SaleSeasonDTO> result = saleSeasonService.partialUpdate(saleSeasonDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /sale-seasons} : get all the Sale Seasons.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Sale Seasons in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<SaleSeasonDTO>>> getAllSaleSeasons(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of SaleSeasons");
        return saleSeasonService
            .countAll()
            .zipWith(saleSeasonService.findAll(pageable).collectList())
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
     * {@code GET  /sale-seasons/:id} : get the "id" saleSeason.
     *
     * @param id the id of the saleSeasonDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the saleSeasonDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<SaleSeasonDTO>> getSaleSeason(@PathVariable("id") Long id) {
        LOG.debug("REST request to get SaleSeason : {}", id);
        Mono<SaleSeasonDTO> saleSeasonDTO = saleSeasonService.findOne(id);
        return ResponseUtil.wrapOrNotFound(saleSeasonDTO);
    }

    /**
     * {@code DELETE  /sale-seasons/:id} : delete the "id" saleSeason.
     *
     * @param id the id of the saleSeasonDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteSaleSeason(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete SaleSeason : {}", id);
        return saleSeasonService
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
