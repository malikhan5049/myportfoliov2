package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.MembershipProgrammeRepository;
import com.okta.developer.mfg.service.MembershipProgrammeService;
import com.okta.developer.mfg.service.dto.MembershipProgrammeDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.MembershipProgramme}.
 */
@RestController
@RequestMapping("/api/membership-programmes")
public class MembershipProgrammeResource {

    private static final Logger LOG = LoggerFactory.getLogger(MembershipProgrammeResource.class);

    private static final String ENTITY_NAME = "mfgMembershipProgramme";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final MembershipProgrammeService membershipProgrammeService;

    private final MembershipProgrammeRepository membershipProgrammeRepository;

    public MembershipProgrammeResource(
        MembershipProgrammeService membershipProgrammeService,
        MembershipProgrammeRepository membershipProgrammeRepository
    ) {
        this.membershipProgrammeService = membershipProgrammeService;
        this.membershipProgrammeRepository = membershipProgrammeRepository;
    }

    /**
     * {@code POST  /membership-programmes} : Create a new membershipProgramme.
     *
     * @param membershipProgrammeDTO the membershipProgrammeDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new membershipProgrammeDTO, or with status {@code 400 (Bad Request)} if the membershipProgramme already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<MembershipProgrammeDTO>> createMembershipProgramme(
        @Valid @RequestBody MembershipProgrammeDTO membershipProgrammeDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to save MembershipProgramme : {}", membershipProgrammeDTO);
        if (membershipProgrammeDTO.getId() != null) {
            throw new BadRequestAlertException("A new membershipProgramme cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return membershipProgrammeService.save(membershipProgrammeDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/membership-programmes/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /membership-programmes/:id} : Updates an existing membershipProgramme.
     *
     * @param id the id of the membershipProgrammeDTO to save.
     * @param membershipProgrammeDTO the membershipProgrammeDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated membershipProgrammeDTO,
     * or with status {@code 400 (Bad Request)} if the membershipProgrammeDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the membershipProgrammeDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<MembershipProgrammeDTO>> updateMembershipProgramme(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody MembershipProgrammeDTO membershipProgrammeDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update MembershipProgramme : {}, {}", id, membershipProgrammeDTO);
        if (membershipProgrammeDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, membershipProgrammeDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return membershipProgrammeRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return membershipProgrammeService
                .update(membershipProgrammeDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /membership-programmes/:id} : Partial updates given fields of an existing membershipProgramme, field will ignore if it is null
     *
     * @param id the id of the membershipProgrammeDTO to save.
     * @param membershipProgrammeDTO the membershipProgrammeDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated membershipProgrammeDTO,
     * or with status {@code 400 (Bad Request)} if the membershipProgrammeDTO is not valid,
     * or with status {@code 404 (Not Found)} if the membershipProgrammeDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the membershipProgrammeDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<MembershipProgrammeDTO>> partialUpdateMembershipProgramme(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody MembershipProgrammeDTO membershipProgrammeDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update MembershipProgramme : {}, {}", id, membershipProgrammeDTO);
        if (membershipProgrammeDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, membershipProgrammeDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return membershipProgrammeRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<MembershipProgrammeDTO> result = membershipProgrammeService.partialUpdate(membershipProgrammeDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /membership-programmes} : get all the Membership Programmes.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Membership Programmes in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<MembershipProgrammeDTO>>> getAllMembershipProgrammes(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of MembershipProgrammes");
        return membershipProgrammeService
            .countAll()
            .zipWith(membershipProgrammeService.findAll(pageable).collectList())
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
     * {@code GET  /membership-programmes/:id} : get the "id" membershipProgramme.
     *
     * @param id the id of the membershipProgrammeDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the membershipProgrammeDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<MembershipProgrammeDTO>> getMembershipProgramme(@PathVariable("id") Long id) {
        LOG.debug("REST request to get MembershipProgramme : {}", id);
        Mono<MembershipProgrammeDTO> membershipProgrammeDTO = membershipProgrammeService.findOne(id);
        return ResponseUtil.wrapOrNotFound(membershipProgrammeDTO);
    }

    /**
     * {@code DELETE  /membership-programmes/:id} : delete the "id" membershipProgramme.
     *
     * @param id the id of the membershipProgrammeDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteMembershipProgramme(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete MembershipProgramme : {}", id);
        return membershipProgrammeService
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
