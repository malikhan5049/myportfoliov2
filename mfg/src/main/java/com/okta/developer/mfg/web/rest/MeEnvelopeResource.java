package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.me.MeProfileService;
import com.okta.developer.mfg.service.me.MeProfileService.BudgetEnvelopeView;
import com.okta.developer.mfg.service.me.MeProfileService.UpsertEnvelopeRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Budget envelopes are signed-in only: the amount never appears on the anonymous surface. Only the JSON body is
 * accepted, so query-string parameters are ignored.
 */
@RestController
@RequestMapping("/api/me/envelopes")
public class MeEnvelopeResource {

    private final IdentityService identityService;
    private final MeProfileService meProfileService;

    public MeEnvelopeResource(IdentityService identityService, MeProfileService meProfileService) {
        this.identityService = identityService;
        this.meProfileService = meProfileService;
    }

    @GetMapping
    public Flux<BudgetEnvelopeView> list() {
        return identityService.requireAuthenticatedSubject().flatMapMany(meProfileService::listEnvelopes);
    }

    @PostMapping
    public Mono<ResponseEntity<BudgetEnvelopeView>> create(@RequestBody(required = false) Mono<UpsertEnvelopeRequest> body) {
        Mono<UpsertEnvelopeRequest> request = (body == null ? Mono.<UpsertEnvelopeRequest>empty() : body).switchIfEmpty(
            Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required"))
        );
        return identityService
            .requireAuthenticatedSubject()
            .flatMap(subject -> request.flatMap(req -> meProfileService.createEnvelope(subject, req)))
            .map(view -> ResponseEntity.status(HttpStatus.CREATED).body(view));
    }
}
