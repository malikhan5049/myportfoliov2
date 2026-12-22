package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.AnonymousIdentityService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Anonymous identity issuance. {@code POST /api/identity/anonymous} is the one public write allowed without a token;
 * it returns the caller's {@code anon:} key and sets the HttpOnly {@code mfg_anon} cookie.
 */
@RestController
@RequestMapping("/api/identity")
public class IdentityResource {

    private final AnonymousIdentityService anonymousIdentityService;

    public IdentityResource(AnonymousIdentityService anonymousIdentityService) {
        this.anonymousIdentityService = anonymousIdentityService;
    }

    @PostMapping("/anonymous")
    public Mono<AnonymousIdentityService.AnonymousKeyResponse> anonymous(ServerWebExchange exchange) {
        return anonymousIdentityService.issueOrReuse(exchange);
    }
}