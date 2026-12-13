package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.UserCardRepository;
import com.okta.developer.mfg.service.UserCardService;
import com.okta.developer.mfg.service.dto.UserCardDTO;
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
 * REST controller for managing {@link com.okta.developer.mfg.domain.UserCard}.
 */
@RestController
@RequestMapping("/api/user-cards")
public class UserCardResource {

    private static final Logger LOG = LoggerFactory.getLogger(UserCardResource.class);

    private static final String ENTITY_NAME = "mfgUserCard";

    @Value("${jhipster.clientApp.name:mfg}")
    private String applicationName;

    private final UserCardService userCardService;

    private final UserCardRepository userCardRepository;

    public UserCardResource(UserCardService userCardService, UserCardRepository userCardRepository) {
        this.userCardService = userCardService;
        this.userCardRepository = userCardRepository;
    }

    /**
     * {@code POST  /user-cards} : Create a new userCard.
     *
     * @param userCardDTO the userCardDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new userCardDTO, or with status {@code 400 (Bad Request)} if the userCard already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public Mono<ResponseEntity<UserCardDTO>> createUserCard(@Valid @RequestBody UserCardDTO userCardDTO) throws URISyntaxException {
        LOG.debug("REST request to save UserCard : {}", userCardDTO);
        if (userCardDTO.getId() != null) {
            throw new BadRequestAlertException("A new userCard cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return userCardService.save(userCardDTO).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/user-cards/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /user-cards/:id} : Updates an existing userCard.
     *
     * @param id the id of the userCardDTO to save.
     * @param userCardDTO the userCardDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated userCardDTO,
     * or with status {@code 400 (Bad Request)} if the userCardDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the userCardDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public Mono<ResponseEntity<UserCardDTO>> updateUserCard(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody UserCardDTO userCardDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to update UserCard : {}, {}", id, userCardDTO);
        if (userCardDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, userCardDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return userCardRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return userCardService
                .update(userCardDTO)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /user-cards/:id} : Partial updates given fields of an existing userCard, field will ignore if it is null
     *
     * @param id the id of the userCardDTO to save.
     * @param userCardDTO the userCardDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated userCardDTO,
     * or with status {@code 400 (Bad Request)} if the userCardDTO is not valid,
     * or with status {@code 404 (Not Found)} if the userCardDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the userCardDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public Mono<ResponseEntity<UserCardDTO>> partialUpdateUserCard(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody UserCardDTO userCardDTO
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update UserCard : {}, {}", id, userCardDTO);
        if (userCardDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, userCardDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return userCardRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<UserCardDTO> result = userCardService.partialUpdate(userCardDTO);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /user-cards} : get all the User Cards.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of User Cards in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<UserCardDTO>>> getAllUserCards(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of UserCards");
        return userCardService
            .countAll()
            .zipWith(userCardService.findAll(pageable).collectList())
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
     * {@code GET  /user-cards/:id} : get the "id" userCard.
     *
     * @param id the id of the userCardDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the userCardDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<UserCardDTO>> getUserCard(@PathVariable("id") Long id) {
        LOG.debug("REST request to get UserCard : {}", id);
        Mono<UserCardDTO> userCardDTO = userCardService.findOne(id);
        return ResponseUtil.wrapOrNotFound(userCardDTO);
    }

    /**
     * {@code DELETE  /user-cards/:id} : delete the "id" userCard.
     *
     * @param id the id of the userCardDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteUserCard(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete UserCard : {}", id);
        return userCardService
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
