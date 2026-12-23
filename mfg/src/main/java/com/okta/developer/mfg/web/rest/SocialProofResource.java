package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.search.SocialProofService;
import com.okta.developer.mfg.service.search.SocialProofView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Public read-only social proof for an offer. Anonymous GET is permitted by
 * {@code SecurityConfiguration.PUBLIC_GET_PATTERNS}; an unknown offer is a 404.
 */
@RestController
@RequestMapping("/api/public/offers/{offerId}/social-proof")
public class SocialProofResource {

    private final SocialProofService socialProofService;

    public SocialProofResource(SocialProofService socialProofService) {
        this.socialProofService = socialProofService;
    }

    @GetMapping
    public Mono<SocialProofView> get(@PathVariable("offerId") Long offerId) {
        return socialProofService.socialProof(offerId);
    }
}
