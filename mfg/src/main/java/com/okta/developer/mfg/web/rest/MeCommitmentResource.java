package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.ledger.CommitmentService;
import com.okta.developer.mfg.service.ledger.CommitmentService.CreateCommitmentRequest;
import com.okta.developer.mfg.service.ledger.CommitmentViews.CommitmentView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Commitments owned by the resolved identity (signed-in subject or active anonymous key). */
@RestController
@RequestMapping("/api/me/commitments")
public class MeCommitmentResource {

    private final IdentityService identityService;
    private final CommitmentService commitmentService;

    public MeCommitmentResource(IdentityService identityService, CommitmentService commitmentService) {
        this.identityService = identityService;
        this.commitmentService = commitmentService;
    }

    @GetMapping
    public Flux<CommitmentView> list(ServerWebExchange exchange) {
        return identityService.resolveUserKey(exchange).flatMapMany(commitmentService::list);
    }

    @PostMapping
    public Mono<ResponseEntity<CommitmentView>> create(
        ServerWebExchange exchange,
        @RequestBody(required = false) Mono<CreateCommitmentRequest> body
    ) {
        Mono<CreateCommitmentRequest> request = (body == null ? Mono.<CreateCommitmentRequest>empty() : body).switchIfEmpty(
            Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required"))
        );
        return identityService
            .resolveUserKey(exchange)
            .flatMap(userKey -> request.flatMap(req -> commitmentService.create(userKey, req)))
            .map(view -> ResponseEntity.status(HttpStatus.CREATED).body(view));
    }
}
