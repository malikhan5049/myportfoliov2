package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.ledger.ConfirmService;
import com.okta.developer.mfg.service.ledger.LedgerViews.LedgerResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Signed-in savings ledger with bounded monthly credits. */
@RestController
@RequestMapping("/api/me/ledger")
public class MeLedgerResource {

    private final IdentityService identityService;
    private final ConfirmService confirmService;

    public MeLedgerResource(IdentityService identityService, ConfirmService confirmService) {
        this.identityService = identityService;
        this.confirmService = confirmService;
    }

    @GetMapping
    public Mono<LedgerResponse> ledger() {
        return identityService.requireAuthenticatedSubject().flatMap(confirmService::ledger);
    }
}
