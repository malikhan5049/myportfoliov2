package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.me.FavouriteService;
import com.okta.developer.mfg.service.me.FavouriteService.OfferInterestView;
import com.okta.developer.mfg.service.me.FavouriteService.UpsertInterestRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Watched interests are signed-in only; the identity is resolved from the authenticated subject. */
@RestController
@RequestMapping("/api/me/interests")
public class MeInterestResource {

    private final IdentityService identityService;
    private final FavouriteService favouriteService;

    public MeInterestResource(IdentityService identityService, FavouriteService favouriteService) {
        this.identityService = identityService;
        this.favouriteService = favouriteService;
    }

    @GetMapping
    public Flux<OfferInterestView> list() {
        return identityService.requireAuthenticatedSubject().flatMapMany(favouriteService::listInterests);
    }

    @PutMapping("/{offerId}")
    public Mono<OfferInterestView> upsert(@PathVariable Long offerId, @RequestBody(required = false) Mono<UpsertInterestRequest> body) {
        Mono<UpsertInterestRequest> request = (body == null ? Mono.<UpsertInterestRequest>empty() : body).defaultIfEmpty(
            new UpsertInterestRequest(null, null)
        );
        return identityService
            .requireAuthenticatedSubject()
            .flatMap(subject -> request.flatMap(req -> favouriteService.upsertInterest(subject, offerId, req)));
    }

    @DeleteMapping("/{offerId}")
    public Mono<ResponseEntity<Void>> remove(@PathVariable Long offerId) {
        return identityService
            .requireAuthenticatedSubject()
            .flatMap(subject -> favouriteService.removeInterest(subject, offerId))
            .then(Mono.fromSupplier(() -> ResponseEntity.<Void>noContent().build()));
    }
}
