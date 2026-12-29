package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.repository.TaxonomyTerm;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Public read-only taxonomy catalogue metadata. Anonymous GET is permitted by
 * {@code SecurityConfiguration.PUBLIC_GET_PATTERNS}; when the taxonomy feature flag is off the path returns 404.
 */
@RestController
@RequestMapping("/api/public/offers")
public class TaxonomyResource {

    private final OfferTaxonomyService taxonomy;
    private final MfgFeatureProperties features;

    public TaxonomyResource(OfferTaxonomyService taxonomy, MfgFeatureProperties features) {
        this.taxonomy = taxonomy;
        this.features = features;
    }

    @GetMapping("/taxonomy")
    public Mono<List<TaxonomyTerm>> taxonomy() {
        if (!features.taxonomyEnabled()) {
            return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Taxonomy disabled"));
        }
        return taxonomy.activeTerms();
    }
}
