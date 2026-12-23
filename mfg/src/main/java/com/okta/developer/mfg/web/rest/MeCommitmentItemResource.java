package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.ledger.ConfirmService;
import com.okta.developer.mfg.service.ledger.ConfirmService.ConfirmItemRequest;
import com.okta.developer.mfg.service.ledger.LedgerViews.ConfirmResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/** Signed-in confirmation of a commitment item, which resolves it and may record one savings event. */
@RestController
@RequestMapping("/api/me/commitment-items")
public class MeCommitmentItemResource {

    private final IdentityService identityService;
    private final ConfirmService confirmService;

    public MeCommitmentItemResource(IdentityService identityService, ConfirmService confirmService) {
        this.identityService = identityService;
        this.confirmService = confirmService;
    }

    @PostMapping("/{id}/confirm")
    public Mono<ConfirmResponse> confirm(
        @PathVariable("id") Long id,
        @RequestBody(required = false) Mono<ConfirmItemRequest> body
    ) {
        Mono<ConfirmItemRequest> request = (body == null ? Mono.<ConfirmItemRequest>empty() : body).switchIfEmpty(
            Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required"))
        );
        return identityService
            .requireAuthenticatedSubject()
            .flatMap(subject -> request.flatMap(req -> confirmService.confirm(subject, id, req)));
    }
}
