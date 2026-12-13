package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.CardProductRepository;
import com.okta.developer.mfg.service.CardProductService;
import com.okta.developer.mfg.service.dto.CardProductDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.CardProduct}.
 */
@RestController
@RequestMapping("/api/card-products")
public class CardProductResource {

    private static final Logger LOG = LoggerFactory.getLogger(CardProductResource.class);

    private static final String ENTITY_NAME = "mfgCardProduct";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final CardProductService cardProductService;

    private final CardProductRepository cardProductRepository;

    public CardProductResource(CardProductService cardProductService, CardProductRepository cardProductRepository) {
        this.cardProductService = cardProductService;
        this.cardProductRepository = cardProductRepository;
    }

    /**
     * {@code POST  /card-products} : Create a new cardProduct.
     *
     * @param cardProductDTO the cardProductDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new cardProductDTO, or with status {@code 400 (Bad Request)} if the cardProduct already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<CardProductDTO>> createCardProduct(@Valid @RequestBody CardProductDTO cardProductDTO)
        throws URISyntaxException {
        LOG.debug("REST request to save CardProduct : {}", cardProductDTO);
        if (cardProductDTO.getId() != null) {
            throw new BadRequestAlertException("A new cardProduct cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return cardProductService.save(cardProductDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/card-products/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /card-products/:id} : Updates an existing cardProduct.
     *
     * @param id the id of the cardProductDTO to save.
     * @param cardProductDTO the cardProductDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated cardProductDTO,
     * or with status {@code 400 (Bad Request)} if the cardProductDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the cardProductDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<CardProductDTO>> updateCardProduct(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody CardProductDTO cardProductDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update CardProduct : {}, {}", id, cardProductDTO);
        if (cardProductDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, cardProductDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return cardProductRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return cardProductService
                .update(cardProductDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /card-products/:id} : Partial updates given fields of an existing cardProduct, field will ignore if it is null
     *
     * @param id the id of the cardProductDTO to save.
     * @param cardProductDTO the cardProductDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated cardProductDTO,
     * or with status {@code 400 (Bad Request)} if the cardProductDTO is not valid,
     * or with status {@code 404 (Not Found)} if the cardProductDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the cardProductDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<CardProductDTO>> partialUpdateCardProduct(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody CardProductDTO cardProductDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update CardProduct : {}, {}", id, cardProductDTO);
        if (cardProductDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, cardProductDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return cardProductRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<CardProductDTO> result = cardProductService.partialUpdate(cardProductDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /card-products} : get all the Card Products.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Card Products in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<CardProductDTO>>> getAllCardProducts(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of CardProducts");
        return cardProductService
            .countAll()
            .zipWith(cardProductService.findAll(pageable).collectList())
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
     * {@code GET  /card-products/:id} : get the "id" cardProduct.
     *
     * @param id the id of the cardProductDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the cardProductDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<CardProductDTO>> getCardProduct(@PathVariable("id") Long id) {
        LOG.debug("REST request to get CardProduct : {}", id);
        Mono<CardProductDTO> cardProductDTO = cardProductService.findOne(id);
        return ResponseUtil.wrapOrNotFound(cardProductDTO);
    }

    /**
     * {@code DELETE  /card-products/:id} : delete the "id" cardProduct.
     *
     * @param id the id of the cardProductDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteCardProduct(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete CardProduct : {}", id);
        return cardProductService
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
