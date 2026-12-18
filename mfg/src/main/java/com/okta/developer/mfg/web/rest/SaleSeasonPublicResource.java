package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.browse.PublicCatalogueService;
import com.okta.developer.mfg.service.browse.SaleSeasonView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Public read-only sale-season catalogue. Anonymous GET is permitted by
 * {@code SecurityConfiguration.PUBLIC_GET_PATTERNS}.
 */
@RestController
@RequestMapping("/api/public/sale-seasons")
public class SaleSeasonPublicResource {

    private final PublicCatalogueService catalogue;

    public SaleSeasonPublicResource(PublicCatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping
    public Flux<SaleSeasonView> list() {
        return catalogue.saleSeasons();
    }

    @GetMapping("/{id}")
    public Mono<SaleSeasonView> get(@PathVariable("id") Long id) {
        return catalogue
            .saleSeason(id)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Sale season not found")));
    }
}
