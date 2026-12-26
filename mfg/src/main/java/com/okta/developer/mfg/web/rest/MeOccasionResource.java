package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.ledger.OccasionRequest;
import com.okta.developer.mfg.service.ledger.OccasionService;
import com.okta.developer.mfg.service.ledger.OccasionView;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Planned occasions owned by the resolved identity (signed-in subject or active anonymous key). */
@RestController
@RequestMapping("/api/me/occasions")
public class MeOccasionResource {

    private final IdentityService identityService;
    private final OccasionService occasionService;

    public MeOccasionResource(IdentityService identityService, OccasionService occasionService) {
        this.identityService = identityService;
        this.occasionService = occasionService;
    }

    @GetMapping
    public Flux<OccasionView> list(
        ServerWebExchange exchange,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return identityService.resolveUserKey(exchange).flatMapMany(userKey -> occasionService.list(userKey, from, to));
    }

    @PostMapping
    public Mono<ResponseEntity<OccasionView>> create(
        ServerWebExchange exchange,
        @RequestBody(required = false) Mono<OccasionRequest> body
    ) {
        return identityService
            .resolveUserKey(exchange)
            .flatMap(userKey -> requireBody(body).flatMap(request -> occasionService.create(userKey, request)))
            .map(view -> ResponseEntity.status(HttpStatus.CREATED).body(view));
    }

    @PutMapping("/{id}")
    public Mono<OccasionView> update(
        ServerWebExchange exchange,
        @PathVariable Long id,
        @RequestBody(required = false) Mono<OccasionRequest> body
    ) {
        return identityService
            .resolveUserKey(exchange)
            .flatMap(userKey -> requireBody(body).flatMap(request -> occasionService.update(userKey, id, request)));
    }

    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> delete(ServerWebExchange exchange, @PathVariable Long id) {
        return identityService
            .resolveUserKey(exchange)
            .flatMap(userKey -> occasionService.delete(userKey, id))
            .thenReturn(ResponseEntity.noContent().build());
    }

    private static Mono<OccasionRequest> requireBody(Mono<OccasionRequest> body) {
        return (body == null ? Mono.<OccasionRequest>empty() : body).switchIfEmpty(
            Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required"))
        );
    }
}
