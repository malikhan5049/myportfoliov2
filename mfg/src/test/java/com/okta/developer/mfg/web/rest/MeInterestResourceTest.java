package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.me.FavouriteService;
import com.okta.developer.mfg.service.me.FavouriteService.OfferInterestView;
import com.okta.developer.mfg.service.me.FavouriteService.UpsertInterestRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
class MeInterestResourceTest {

    private static final Instant CREATED_AT = Instant.parse("2027-01-01T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2027-01-01T12:00:00Z");

    @Mock
    private IdentityService identityService;

    @Mock
    private FavouriteService favouriteService;

    private MeInterestResource resource;

    @BeforeEach
    void setUp() {
        resource = new MeInterestResource(identityService, favouriteService);
    }

    @Test
    void list_delegates_the_authenticated_subject() {
        OfferInterestView view = new OfferInterestView(1L, 10L, null, null, CREATED_AT, UPDATED_AT, null, null);
        when(identityService.requireAuthenticatedSubject()).thenReturn(Mono.just("sub-1"));
        when(favouriteService.listInterests("sub-1")).thenReturn(Flux.just(view));

        assertThat(resource.list().collectList().block()).containsExactly(view);
        verify(favouriteService).listInterests("sub-1");
    }

    @Test
    void put_with_empty_body_uses_an_expression_of_interest_without_targets() {
        OfferInterestView view = new OfferInterestView(1L, 10L, null, null, CREATED_AT, UPDATED_AT, null, null);
        when(identityService.requireAuthenticatedSubject()).thenReturn(Mono.just("sub-1"));
        when(favouriteService.upsertInterest("sub-1", 10L, new UpsertInterestRequest(null, null))).thenReturn(Mono.just(view));

        assertThat(resource.upsert(10L, null).block()).isEqualTo(view);
        assertThat(resource.upsert(10L, Mono.empty()).block()).isEqualTo(view);

        verify(favouriteService, times(2)).upsertInterest("sub-1", 10L, new UpsertInterestRequest(null, null));
    }

    @Test
    void put_with_body_passes_targets_through() {
        UpsertInterestRequest body = new UpsertInterestRequest(new BigDecimal("59.00"), LocalDate.of(2027, 2, 1));
        OfferInterestView view = new OfferInterestView(1L, 10L, body.targetPrice(), body.targetDate(), CREATED_AT, UPDATED_AT, null, null);
        when(identityService.requireAuthenticatedSubject()).thenReturn(Mono.just("sub-1"));
        when(favouriteService.upsertInterest("sub-1", 10L, body)).thenReturn(Mono.just(view));

        assertThat(resource.upsert(10L, Mono.just(body)).block()).isEqualTo(view);

        verify(favouriteService).upsertInterest("sub-1", 10L, body);
    }

    @Test
    void remove_returns_no_content() {
        when(identityService.requireAuthenticatedSubject()).thenReturn(Mono.just("sub-1"));
        when(favouriteService.removeInterest("sub-1", 10L)).thenReturn(Mono.empty());

        ResponseEntity<Void> response = resource.remove(10L).block();

        assertThat(response.getStatusCode().value()).isEqualTo(HttpStatus.NO_CONTENT.value());
        verify(favouriteService).removeInterest("sub-1", 10L);
    }

    @Test
    void unauthenticated_identity_error_propagates_unauthorized() {
        when(identityService.requireAuthenticatedSubject()).thenReturn(
            Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"))
        );

        assertThatThrownBy(() -> resource.list().collectList().block()).isInstanceOfSatisfying(ResponseStatusException.class, error ->
            assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
        );
        assertThatThrownBy(() -> resource.upsert(10L, null).block()).isInstanceOfSatisfying(ResponseStatusException.class, error ->
            assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
        );
        assertThatThrownBy(() -> resource.remove(10L).block()).isInstanceOfSatisfying(ResponseStatusException.class, error ->
            assertThat(error.getStatusCode().value()).isEqualTo(HttpStatus.UNAUTHORIZED.value())
        );
        verifyNoInteractions(favouriteService);
    }
}
