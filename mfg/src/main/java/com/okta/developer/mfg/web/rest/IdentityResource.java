package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.AnonymousIdentityService;
import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.identity.MergeResponse;
import com.okta.developer.mfg.service.identity.MergeService;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Anonymous identity issuance and merge. {@code POST /api/identity/anonymous} is the one public write allowed without
 * a token; it returns the caller's {@code anon:} key and sets the HttpOnly {@code mfg_anon} cookie.
 * {@code POST /api/identity/merge} requires a signed-in subject and reads the anonymous key only from that cookie.
 */
@RestController
@RequestMapping("/api/identity")
public class IdentityResource {

    private final AnonymousIdentityService anonymousIdentityService;
    private final IdentityService identityService;
    private final MergeService mergeService;

    public IdentityResource(
        AnonymousIdentityService anonymousIdentityService,
        IdentityService identityService,
        MergeService mergeService
    ) {
        this.anonymousIdentityService = anonymousIdentityService;
        this.identityService = identityService;
        this.mergeService = mergeService;
    }

    @PostMapping("/anonymous")
    public Mono<AnonymousIdentityService.AnonymousKeyResponse> anonymous(ServerWebExchange exchange) {
        return anonymousIdentityService.issueOrReuse(exchange);
    }

    @PostMapping("/merge")
    public Mono<MergeResponse> merge(
        ServerWebExchange exchange,
        @RequestBody(required = false) Mono<Map<String, Object>> body
    ) {
        Mono<Map<String, Object>> ignoredBody = body == null ? Mono.empty() : body;
        return ignoredBody
            .then(identityService.requireAuthenticatedSubject())
            .flatMap(subject -> mergeService.merge(subject, identityService.anonymousToken(exchange).orElse(null)));
    }
}
