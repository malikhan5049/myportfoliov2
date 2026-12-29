package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.search.OfferInsightsResponse;
import com.okta.developer.mfg.service.search.OfferInsightsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Public global offer insights. Anonymous GET is permitted by {@code SecurityConfiguration.PUBLIC_GET_PATTERNS}.
 * Only the optional {@code countryCode} parameter is accepted; location parameters are neither declared nor used.
 * The endpoint returns 404 while the insights feature flag is off.
 */
@RestController
@RequestMapping("/api/offers")
public class OfferInsightsResource {

    private final OfferInsightsService insightsService;

    public OfferInsightsResource(OfferInsightsService insightsService) {
        this.insightsService = insightsService;
    }

    @GetMapping("/insights")
    public Mono<OfferInsightsResponse> insights(@RequestParam(name = "countryCode", required = false) String countryCode) {
        return insightsService.insights(countryCode);
    }
}
