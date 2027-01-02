package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.me.FavouriteService;
import com.okta.developer.mfg.service.me.FavouriteService.FavouriteView;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class MeFavouriteResourceTest {

    private static final Instant CREATED_AT = Instant.parse("2027-01-01T10:00:00Z");

    @Mock
    private IdentityService identityService;

    @Mock
    private FavouriteService favouriteService;

    private MeFavouriteResource resource;

    @BeforeEach
    void setUp() {
        resource = new MeFavouriteResource(identityService, favouriteService);
    }

    @Test
    void list_delegates_the_authenticated_subject() {
        FavouriteView view = new FavouriteView(1L, 10L, CREATED_AT, null, null);
        when(identityService.requireAuthenticatedSubject()).thenReturn(Mono.just("sub-1"));
        when(favouriteService.listFavourites("sub-1")).thenReturn(Flux.just(view));

        assertThat(resource.list().collectList().block()).containsExactly(view);
        verify(favouriteService).listFavourites("sub-1");
    }

    @Test
    void add_returns_created_with_the_service_view() {
        FavouriteView view = new FavouriteView(1L, 10L, CREATED_AT, null, null);
        when(identityService.requireAuthenticatedSubject()).thenReturn(Mono.just("sub-1"));
        when(favouriteService.addFavourite("sub-1", 10L)).thenReturn(Mono.just(view));

        ResponseEntity<FavouriteView> response = resource.add(10L).block();

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.CREATED.value());
        assertThat(response.getBody()).isEqualTo(view);
        verify(favouriteService).addFavourite("sub-1", 10L);
    }

    @Test
    void remove_returns_no_content() {
        when(identityService.requireAuthenticatedSubject()).thenReturn(Mono.just("sub-1"));
        when(favouriteService.removeFavourite("sub-1", 10L)).thenReturn(Mono.empty());

        ResponseEntity<Void> response = resource.remove(10L).block();

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.NO_CONTENT.value());
        verify(favouriteService).removeFavourite("sub-1", 10L);
    }

    @Test
    void unauthenticated_identity_error_propagates_unauthorized() {
        when(identityService.requireAuthenticatedSubject()).thenReturn(
            Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"))
        );

        assertThatThrownBy(() -> resource.list().collectList().block()).isInstanceOfSatisfying(ResponseStatusException.class, error ->
            assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
        );
        assertThatThrownBy(() -> resource.add(10L).block()).isInstanceOfSatisfying(ResponseStatusException.class, error ->
            assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
        );
        assertThatThrownBy(() -> resource.remove(10L).block()).isInstanceOfSatisfying(ResponseStatusException.class, error ->
            assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
        );
        verifyNoInteractions(favouriteService);
    }
}
