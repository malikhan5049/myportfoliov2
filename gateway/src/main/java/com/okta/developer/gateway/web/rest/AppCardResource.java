package com.okta.developer.gateway.web.rest;

import com.okta.developer.gateway.domain.AppCard;
import com.okta.developer.gateway.repository.AppCardRepository;
import com.okta.developer.gateway.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.ForwardedHeaderUtils;
import reactor.core.publisher.Mono;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.PaginationUtil;
import tech.jhipster.web.util.reactive.ResponseUtil;

/**
 * REST controller for managing {@link com.okta.developer.gateway.domain.AppCard}.
 */
@RestController
@RequestMapping("/api/app-cards")
@Transactional(rollbackFor = Exception.class)
public class AppCardResource {

    private static final Logger LOG = LoggerFactory.getLogger(AppCardResource.class);

    private static final String ENTITY_NAME = "appCard";

    @Value("${jhipster.clientApp.name:gateway}")
    private String applicationName;

    private final AppCardRepository appCardRepository;

    public AppCardResource(AppCardRepository appCardRepository) {
        this.appCardRepository = appCardRepository;
    }

    /**
     * {@code POST  /app-cards} : Create a new appCard.
     *
     * @param appCard the appCard to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new appCard, or with status {@code 400 (Bad Request)} if the appCard already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public Mono<ResponseEntity<AppCard>> createAppCard(@Valid @RequestBody AppCard appCard) throws URISyntaxException {
        LOG.debug("REST request to save AppCard : {}", appCard);
        if (appCard.getId() != null) {
            throw new BadRequestAlertException("A new appCard cannot already have an ID", ENTITY_NAME, "idexists");
        }
        return appCardRepository.save(appCard).map(result -> {
            try {
                return ResponseEntity.created(new URI("/api/app-cards/" + result.getId()))
                    .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                    .body(result);
            } catch (URISyntaxException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * {@code PUT  /app-cards/:id} : Updates an existing appCard.
     *
     * @param id the id of the appCard to save.
     * @param appCard the appCard to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated appCard,
     * or with status {@code 400 (Bad Request)} if the appCard is not valid,
     * or with status {@code 500 (Internal Server Error)} if the appCard couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public Mono<ResponseEntity<AppCard>> updateAppCard(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody AppCard appCard
    ) throws URISyntaxException {
        LOG.debug("REST request to update AppCard : {}, {}", id, appCard);
        if (appCard.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, appCard.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return appCardRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            return appCardRepository
                .save(appCard)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(result ->
                    ResponseEntity.ok()
                        .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
                        .body(result)
                );
        });
    }

    /**
     * {@code PATCH  /app-cards/:id} : Partial updates given fields of an existing appCard, field will ignore if it is null
     *
     * @param id the id of the appCard to save.
     * @param appCard the appCard to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated appCard,
     * or with status {@code 400 (Bad Request)} if the appCard is not valid,
     * or with status {@code 404 (Not Found)} if the appCard is not found,
     * or with status {@code 500 (Internal Server Error)} if the appCard couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public Mono<ResponseEntity<AppCard>> partialUpdateAppCard(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @Valid @RequestBody AppCard appCard
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update AppCard : {}, {}", id, appCard);
        if (appCard.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, appCard.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        return appCardRepository.existsById(id).flatMap(exists -> {
            if (!exists) {
                return Mono.error(new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
            }

            Mono<AppCard> result = appCardRepository
                .findById(appCard.getId())
                .map(existingAppCard -> {
                    updateIfPresent(existingAppCard::setTitle, appCard.getTitle());
                    updateIfPresent(existingAppCard::setDescription, appCard.getDescription());
                    updateIfPresent(existingAppCard::setClassification, appCard.getClassification());
                    updateIfPresent(existingAppCard::setTags, appCard.getTags());
                    updateIfPresent(existingAppCard::setInternal, appCard.getInternal());
                    updateIfPresent(existingAppCard::setServiceKey, appCard.getServiceKey());
                    updateIfPresent(existingAppCard::setDeveloperName, appCard.getDeveloperName());
                    updateIfPresent(existingAppCard::setDeveloperAvatarUrl, appCard.getDeveloperAvatarUrl());
                    updateIfPresent(existingAppCard::setCoverImageUrl, appCard.getCoverImageUrl());
                    updateIfPresent(existingAppCard::setTargetUrl, appCard.getTargetUrl());
                    updateIfPresent(existingAppCard::setRepoUrl, appCard.getRepoUrl());
                    updateIfPresent(existingAppCard::setAppStoreUrl, appCard.getAppStoreUrl());
                    updateIfPresent(existingAppCard::setMenuLinks, appCard.getMenuLinks());
                    updateIfPresent(existingAppCard::setAddedDate, appCard.getAddedDate());
                    updateIfPresent(existingAppCard::setSetupMinutes, appCard.getSetupMinutes());
                    updateIfPresent(existingAppCard::setUpvotes, appCard.getUpvotes());
                    updateIfPresent(existingAppCard::setDownvotes, appCard.getDownvotes());
                    updateIfPresent(existingAppCard::setCommentCount, appCard.getCommentCount());
                    updateIfPresent(existingAppCard::setImpressions, appCard.getImpressions());

                    return existingAppCard;
                })
                .flatMap(appCardRepository::save);

            return result.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND))).map(res ->
                ResponseEntity.ok()
                    .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, res.getId().toString()))
                    .body(res)
            );
        });
    }

    /**
     * {@code GET  /app-cards} : get all the App Cards.
     *
     * @param pageable the pagination information.
     * @param request a {@link ServerHttpRequest} request.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of App Cards in body.
     */
    @GetMapping(value = "", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<List<AppCard>>> getAllAppCards(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        ServerHttpRequest request
    ) {
        LOG.debug("REST request to get a page of AppCards");
        return appCardRepository
            .count()
            .zipWith(appCardRepository.findAllBy(pageable).collectList())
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
     * {@code GET  /app-cards/:id} : get the "id" appCard.
     *
     * @param id the id of the appCard to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the appCard, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<AppCard>> getAppCard(@PathVariable("id") Long id) {
        LOG.debug("REST request to get AppCard : {}", id);
        Mono<AppCard> appCard = appCardRepository.findById(id);
        return ResponseUtil.wrapOrNotFound(appCard);
    }

    /**
     * {@code DELETE  /app-cards/:id} : delete the "id" appCard.
     *
     * @param id the id of the appCard to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public Mono<ResponseEntity<Void>> deleteAppCard(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete AppCard : {}", id);
        return appCardRepository
            .deleteById(id)
            .then(
                Mono.just(
                    ResponseEntity.noContent()
                        .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
                        .build()
                )
            );
    }

    private <T> void updateIfPresent(Consumer<T> setter, T value) {
        if (value != null) {
            setter.accept(value);
        }
    }
}
