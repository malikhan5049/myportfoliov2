package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.CommitmentItemRepository;
import com.okta.developer.mfg.service.CommitmentItemService;
import com.okta.developer.mfg.service.dto.CommitmentItemDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.CommitmentItem}.
 */
@RestController
@RequestMapping("/api/commitment-items")
public class CommitmentItemResource {

    private static final Logger LOG = LoggerFactory.getLogger(CommitmentItemResource.class);

    private static final String ENTITY_NAME = "mfgCommitmentItem";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final CommitmentItemService commitmentItemService;

    private final CommitmentItemRepository commitmentItemRepository;

    public CommitmentItemResource(CommitmentItemService commitmentItemService, CommitmentItemRepository commitmentItemRepository) {
        this.commitmentItemService = commitmentItemService;
        this.commitmentItemRepository = commitmentItemRepository;
    }

    /**
     * {@code POST  /commitment-items} : Create a new commitmentItem.
     *
     * @param commitmentItemDTO the commitmentItemDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new commitmentItemDTO, or with status {@code 400 (Bad Request)} if the commitmentItem already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<CommitmentItemDTO>> createCommitmentItem(@Valid @RequestBody CommitmentItemDTO commitmentItemDTO)
        throws URISyntaxException {
        LOG.debug("REST request to save CommitmentItem : {}", commitmentItemDTO);
        if (commitmentItemDTO.getId() != null) {
            throw new BadRequestAlertException("A new commitmentItem cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return commitmentItemService.save(commitmentItemDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/commitment-items/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /commitment-items/:id} : Updates an existing commitmentItem.
     *
     * @param id the id of the commitmentItemDTO to save.
     * @param commitmentItemDTO the commitmentItemDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated commitmentItemDTO,
     * or with status {@code 400 (Bad Request)} if the commitmentItemDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the commitmentItemDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<CommitmentItemDTO>> updateCommitmentItem(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody CommitmentItemDTO commitmentItemDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update CommitmentItem : {}, {}", id, commitmentItemDTO);
        if (commitmentItemDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, commitmentItemDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return commitmentItemRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return commitmentItemService
                .update(commitmentItemDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /commitment-items/:id} : Partial updates given fields of an existing commitmentItem, field will ignore if it is null
     *
     * @param id the id of the commitmentItemDTO to save.
     * @param commitmentItemDTO the commitmentItemDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated commitmentItemDTO,
     * or with status {@code 400 (Bad Request)} if the commitmentItemDTO is not valid,
     * or with status {@code 404 (Not Found)} if the commitmentItemDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the commitmentItemDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<CommitmentItemDTO>> partialUpdateCommitmentItem(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody CommitmentItemDTO commitmentItemDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update CommitmentItem : {}, {}", id, commitmentItemDTO);
        if (commitmentItemDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, commitmentItemDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return commitmentItemRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<CommitmentItemDTO> result = commitmentItemService.partialUpdate(commitmentItemDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /commitment-items} : get all the Commitment Items.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Commitment Items in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<CommitmentItemDTO>>> getAllCommitmentItems(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of CommitmentItems");
        return commitmentItemService
            .countAll()
            .zipWith(commitmentItemService.findAll(pageable).collectList())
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
     * {@code GET  /commitment-items/:id} : get the "id" commitmentItem.
     *
     * @param id the id of the commitmentItemDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the commitmentItemDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<CommitmentItemDTO>> getCommitmentItem(@PathVariable("id") Long id) {
        LOG.debug("REST request to get CommitmentItem : {}", id);
        Mono<CommitmentItemDTO> commitmentItemDTO = commitmentItemService.findOne(id);
        return ResponseUtil.wrapOrNotFound(commitmentItemDTO);
    }

    /**
     * {@code DELETE  /commitment-items/:id} : delete the "id" commitmentItem.
     *
     * @param id the id of the commitmentItemDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteCommitmentItem(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete CommitmentItem : {}", id);
        return commitmentItemService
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
