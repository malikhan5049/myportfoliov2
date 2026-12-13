package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.CommitmentRepository;
import com.okta.developer.mfg.service.CommitmentService;
import com.okta.developer.mfg.service.dto.CommitmentDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.Commitment}.
 */
@RestController
@RequestMapping("/api/commitments")
public class CommitmentResource {

    private static final Logger LOG = LoggerFactory.getLogger(CommitmentResource.class);

    private static final String ENTITY_NAME = "mfgCommitment";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final CommitmentService commitmentService;

    private final CommitmentRepository commitmentRepository;

    public CommitmentResource(CommitmentService commitmentService, CommitmentRepository commitmentRepository) {
        this.commitmentService = commitmentService;
        this.commitmentRepository = commitmentRepository;
    }

    /**
     * {@code POST  /commitments} : Create a new commitment.
     *
     * @param commitmentDTO the commitmentDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new commitmentDTO, or with status {@code 400 (Bad Request)} if the commitment already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<CommitmentDTO>> createCommitment(@Valid @RequestBody CommitmentDTO commitmentDTO) throws URISyntaxException {
        LOG.debug("REST request to save Commitment : {}", commitmentDTO);
        if (commitmentDTO.getId() != null) {
            throw new BadRequestAlertException("A new commitment cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return commitmentService.save(commitmentDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/commitments/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /commitments/:id} : Updates an existing commitment.
     *
     * @param id the id of the commitmentDTO to save.
     * @param commitmentDTO the commitmentDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated commitmentDTO,
     * or with status {@code 400 (Bad Request)} if the commitmentDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the commitmentDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<CommitmentDTO>> updateCommitment(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody CommitmentDTO commitmentDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update Commitment : {}, {}", id, commitmentDTO);
        if (commitmentDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, commitmentDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return commitmentRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return commitmentService
                .update(commitmentDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /commitments/:id} : Partial updates given fields of an existing commitment, field will ignore if it is null
     *
     * @param id the id of the commitmentDTO to save.
     * @param commitmentDTO the commitmentDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated commitmentDTO,
     * or with status {@code 400 (Bad Request)} if the commitmentDTO is not valid,
     * or with status {@code 404 (Not Found)} if the commitmentDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the commitmentDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<CommitmentDTO>> partialUpdateCommitment(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody CommitmentDTO commitmentDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update Commitment : {}, {}", id, commitmentDTO);
        if (commitmentDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, commitmentDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return commitmentRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<CommitmentDTO> result = commitmentService.partialUpdate(commitmentDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /commitments} : get all the Commitments.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Commitments in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<CommitmentDTO>>> getAllCommitments(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of Commitments");
        return commitmentService
            .countAll()
            .zipWith(commitmentService.findAll(pageable).collectList())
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
     * {@code GET  /commitments/:id} : get the "id" commitment.
     *
     * @param id the id of the commitmentDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the commitmentDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<CommitmentDTO>> getCommitment(@PathVariable("id") Long id) {
        LOG.debug("REST request to get Commitment : {}", id);
        Mono<CommitmentDTO> commitmentDTO = commitmentService.findOne(id);
        return ResponseUtil.wrapOrNotFound(commitmentDTO);
    }

    /**
     * {@code DELETE  /commitments/:id} : delete the "id" commitment.
     *
     * @param id the id of the commitmentDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteCommitment(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete Commitment : {}", id);
        return commitmentService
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
