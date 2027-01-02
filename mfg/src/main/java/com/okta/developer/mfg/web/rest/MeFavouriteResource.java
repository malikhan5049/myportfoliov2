package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.me.FavouriteService;
import com.okta.developer.mfg.service.me.FavouriteService.FavouriteView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Favourited offers are signed-in only; the identity is resolved from the authenticated subject. */
@RestController
@RequestMapping("/api/me/favourites")
public class MeFavouriteResource {

    private final IdentityService identityService;
    private final FavouriteService favouriteService;

    public MeFavouriteResource(IdentityService identityService, FavouriteService favouriteService) {
        this.identityService = identityService;
        this.favouriteService = favouriteService;
    }

    @GetMapping
    public Flux<FavouriteView> list() {
        return identityService.requireAuthenticatedSubject().flatMapMany(favouriteService::listFavourites);
    }

    @PostMapping("/{offerId}")
    public Mono<ResponseEntity<FavouriteView>> add(@PathVariable Long offerId) {
        return identityService
            .requireAuthenticatedSubject()
            .flatMap(subject -> favouriteService.addFavourite(subject, offerId))
            .map(view -> ResponseEntity.status(HttpStatus.CREATED).body(view));
    }

    @DeleteMapping("/{offerId}")
    public Mono<ResponseEntity<Void>> remove(@PathVariable Long offerId) {
        return identityService
            .requireAuthenticatedSubject()
            .flatMap(subject -> favouriteService.removeFavourite(subject, offerId))
            .then(Mono.fromSupplier(() -> ResponseEntity.<Void>noContent().build()));
    }
}
