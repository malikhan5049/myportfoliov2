package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.repository.OfferDetail;
import com.okta.developer.mfg.service.browse.PublicCatalogueService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Public read-only offer detail. Anonymous GET is permitted by {@code SecurityConfiguration.PUBLIC_GET_PATTERNS};
 * an offer that is not servable (missing, BACKGROUND, WITHDRAWN or outside its window) is a 404.
 */
@RestController
@RequestMapping("/api/public/offers")
public class OfferDetailResource {

    private final PublicCatalogueService catalogue;

    public OfferDetailResource(PublicCatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping("/{id}")
    public Mono<OfferDetail> get(@PathVariable("id") Long id) {
        return catalogue
            .offerDetail(id)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found")));
    }
}
