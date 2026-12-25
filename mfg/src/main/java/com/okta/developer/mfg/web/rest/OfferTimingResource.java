package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.timing.TimingAnswerView;
import com.okta.developer.mfg.service.timing.TimingService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Public read-only timing answer for an offer. Anonymous GET is permitted by
 * {@code SecurityConfiguration.PUBLIC_GET_PATTERNS}; an unknown or unservable offer is a 404.
 */
@RestController
@RequestMapping("/api/public/offers")
public class OfferTimingResource {

    private final TimingService timingService;

    public OfferTimingResource(TimingService timingService) {
        this.timingService = timingService;
    }

    @GetMapping("/{id}/timing")
    public Mono<TimingAnswerView> get(@PathVariable("id") Long id) {
        return timingService
            .answerForOffer(id)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found")));
    }
}
