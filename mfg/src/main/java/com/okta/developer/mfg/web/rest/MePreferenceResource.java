package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.me.MeProfileService;
import com.okta.developer.mfg.service.me.MeProfileService.PreferenceSignalRequest;
import com.okta.developer.mfg.service.me.MeProfileService.PreferenceSignalView;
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

/** Preference signals owned by the resolved identity (signed-in subject or active anonymous key). */
@RestController
@RequestMapping("/api/me/preferences")
public class MePreferenceResource {

    private final IdentityService identityService;
    private final MeProfileService meProfileService;

    public MePreferenceResource(IdentityService identityService, MeProfileService meProfileService) {
        this.identityService = identityService;
        this.meProfileService = meProfileService;
    }

    @GetMapping
    public Flux<PreferenceSignalView> list(ServerWebExchange exchange) {
        return identityService.resolveUserKey(exchange).flatMapMany(meProfileService::listPreferences);
    }

    @PostMapping
    public Mono<ResponseEntity<PreferenceSignalView>> create(
        ServerWebExchange exchange,
        @RequestBody(required = false) Mono<PreferenceSignalRequest> body
    ) {
        Mono<PreferenceSignalRequest> request = (body == null
                ? Mono.<PreferenceSignalRequest>empty()
                : body).switchIfEmpty(
                Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required"))
            );
        return identityService
            .resolveUserKey(exchange)
            .flatMap(userKey -> request.flatMap(req -> meProfileService.createPreference(userKey, req)))
            .map(view -> ResponseEntity.status(HttpStatus.CREATED).body(view));
    }
}
