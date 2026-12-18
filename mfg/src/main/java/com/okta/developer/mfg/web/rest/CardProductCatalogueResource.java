package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.browse.CardProductView;
import com.okta.developer.mfg.service.browse.PublicCatalogueService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Public read-only card-product catalogue. Only the display {@link CardProductView} is exposed, and anonymous GET
 * is permitted by {@code SecurityConfiguration.PUBLIC_GET_PATTERNS}.
 */
@RestController
@RequestMapping("/api/public/card-products")
public class CardProductCatalogueResource {

    private final PublicCatalogueService catalogue;

    public CardProductCatalogueResource(PublicCatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping
    public Flux<CardProductView> list() {
        return catalogue.cardProducts();
    }

    @GetMapping("/{id}")
    public Mono<CardProductView> get(@PathVariable("id") Long id) {
        return catalogue
            .cardProduct(id)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Card product not found")));
    }
}
