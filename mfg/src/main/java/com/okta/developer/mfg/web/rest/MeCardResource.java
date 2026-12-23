package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.me.MeProfileService;
import com.okta.developer.mfg.service.me.MeProfileService.CreateUserCardRequest;
import com.okta.developer.mfg.service.me.MeProfileService.UserCardView;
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

/** Cards owned by the resolved identity (signed-in subject or active anonymous key). */
@RestController
@RequestMapping("/api/me/cards")
public class MeCardResource {

    private final IdentityService identityService;
    private final MeProfileService meProfileService;

    public MeCardResource(IdentityService identityService, MeProfileService meProfileService) {
        this.identityService = identityService;
        this.meProfileService = meProfileService;
    }

    @GetMapping
    public Flux<UserCardView> list(ServerWebExchange exchange) {
        return identityService.resolveUserKey(exchange).flatMapMany(meProfileService::listCards);
    }

    @PostMapping
    public Mono<ResponseEntity<UserCardView>> create(
        ServerWebExchange exchange,
        @RequestBody(required = false) Mono<CreateUserCardRequest> body
    ) {
        Mono<CreateUserCardRequest> request = (body == null ? Mono.<CreateUserCardRequest>empty() : body).switchIfEmpty(
            Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required"))
        );
        return identityService
            .resolveUserKey(exchange)
            .flatMap(userKey -> request.flatMap(req -> meProfileService.createCard(userKey, req)))
            .map(view -> ResponseEntity.status(HttpStatus.CREATED).body(view));
    }
}
