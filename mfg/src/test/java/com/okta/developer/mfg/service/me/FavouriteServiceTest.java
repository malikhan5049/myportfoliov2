package com.okta.developer.mfg.service.me;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.repository.MeFavouriteRepository;
import com.okta.developer.mfg.repository.MeFavouriteRepository.CardMatchRow;
import com.okta.developer.mfg.repository.MeFavouriteRepository.FavouriteOfferRow;
import com.okta.developer.mfg.repository.MeFavouriteRepository.OfferCardRow;
import com.okta.developer.mfg.repository.MeFavouriteRepository.OfferInterestRow;
import com.okta.developer.mfg.service.me.FavouriteService.UpsertInterestRequest;
import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.GoodTimeReason;
import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.GoodTimeVerdict;
import com.okta.developer.mfg.service.timing.TimingAnswer;
import com.okta.developer.mfg.service.timing.TimingAnswerView;
import com.okta.developer.mfg.service.timing.TimingReasonCode;
import com.okta.developer.mfg.service.timing.TimingService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class FavouriteServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-02T08:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 2);
    private static final Instant CREATED_AT = Instant.parse("2027-01-01T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2027-01-01T12:00:00Z");

    @Mock
    private MeFavouriteRepository repository;

    @Mock
    private TimingService timingService;

    private FavouriteService service;

    @BeforeEach
    void setUp() {
        service = new FavouriteService(repository, timingService, new FavouriteSuggestionRules(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void addFavourite_rejects_missing_or_non_positive_offer_id() {
        for (Long offerId : new Long[] { null, 0L, -5L }) {
            StepVerifier.create(service.addFavourite("sub-1", offerId))
                .expectErrorSatisfies(error -> assertStatus(error, HttpStatus.BAD_REQUEST, "offerId must be positive"))
                .verify();
        }
        verifyNoInteractions(repository, timingService);
    }

    @Test
    void addFavourite_unknown_offer_fails_not_found_without_writing() {
        when(repository.offerExists(999L)).thenReturn(Mono.just(false));

        StepVerifier.create(service.addFavourite("sub-1", 999L))
            .expectErrorSatisfies(error -> assertStatus(error, HttpStatus.NOT_FOUND, "Unknown offer"))
            .verify();

        verify(repository, never()).insertFavourite(anyString(), anyLong(), any());
        verify(repository, never()).findFavourite(anyString(), anyLong());
        verifyNoInteractions(timingService);
    }

    @Test
    void addFavourite_inserts_and_composes_suggestion() {
        when(repository.offerExists(10L)).thenReturn(Mono.just(true));
        when(repository.insertFavourite("sub-1", 10L, NOW)).thenReturn(Mono.just(1L));
        FavouriteOfferRow row = new FavouriteOfferRow(1L, 10L, CREATED_AT, offer(10L, "80.00", "100.00", null, null));
        when(repository.findFavourite("sub-1", 10L)).thenReturn(Mono.just(row));
        when(timingService.answerForOffer(10L)).thenReturn(Mono.just(timing(10L, TimingAnswer.BUY_NOW, null)));
        when(repository.nearestUpcomingWindowEnd(10L, TODAY)).thenReturn(Mono.empty());
        when(repository.findBestCardMatch("sub-1", 10L)).thenReturn(
            Mono.just(new CardMatchRow(42L, "Al Rajhi", "Visa Platinum", "VISA", "CREDIT", "PLATINUM", "My card", "EXACT_CARD"))
        );

        StepVerifier.create(service.addFavourite("sub-1", 10L))
            .assertNext(view -> {
                assertThat(view.id()).isEqualTo(1L);
                assertThat(view.offerId()).isEqualTo(10L);
                assertThat(view.createdAt()).isEqualTo(CREATED_AT);
                assertThat(view.offer().id()).isEqualTo(10L);
                assertThat(view.offer().titleEn()).isEqualTo("Title 10");
                assertThat(view.offer().merchantNameEn()).isEqualTo("Merchant 10");
                assertThat(view.offer().price()).isEqualByComparingTo("80.00");
                assertThat(view.offer().originalPrice()).isEqualByComparingTo("100.00");
                assertThat(view.offer().status()).isEqualTo("ACTIVE");
                assertThat(view.suggestion().bestTime().goodTimeNow()).isTrue();
                assertThat(view.suggestion().bestTime().verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW.name());
                assertThat(view.suggestion().bestTime().reason()).isEqualTo(GoodTimeReason.DISCOUNT_THRESHOLD.name());
                assertThat(view.suggestion().bestTime().waitUntil()).isNull();
                assertThat(view.suggestion().bestTime().windowEndsOn()).isNull();
                assertThat(view.suggestion().bestCard()).isNotNull();
                assertThat(view.suggestion().bestCard().cardProductId()).isEqualTo(42L);
                assertThat(view.suggestion().bestCard().label()).isEqualTo("My card");
                assertThat(view.suggestion().bestCard().matchKind()).isEqualTo("EXACT_CARD");
            })
            .verifyComplete();

        verify(repository).insertFavourite("sub-1", 10L, NOW);
    }

    @Test
    void addFavourite_idempotent_add_returns_existing_row_with_window_suggestion() {
        when(repository.offerExists(10L)).thenReturn(Mono.just(true));
        when(repository.insertFavourite("sub-1", 10L, NOW)).thenReturn(Mono.just(42L));
        FavouriteOfferRow existing = new FavouriteOfferRow(
            42L,
            10L,
            CREATED_AT.minusSeconds(3600),
            offer(10L, "90.00", "100.00", null, null)
        );
        when(repository.findFavourite("sub-1", 10L)).thenReturn(Mono.just(existing));
        when(timingService.answerForOffer(10L)).thenReturn(Mono.empty());
        LocalDate windowEnd = TODAY.plusDays(2);
        when(repository.nearestUpcomingWindowEnd(10L, TODAY)).thenReturn(Mono.just(windowEnd));
        when(repository.findBestCardMatch("sub-1", 10L)).thenReturn(Mono.empty());

        StepVerifier.create(service.addFavourite("sub-1", 10L))
            .assertNext(view -> {
                assertThat(view.id()).isEqualTo(42L);
                assertThat(view.createdAt()).isEqualTo(CREATED_AT.minusSeconds(3600));
                assertThat(view.suggestion().bestTime().goodTimeNow()).isTrue();
                assertThat(view.suggestion().bestTime().verdict()).isEqualTo(GoodTimeVerdict.GOOD_NOW.name());
                assertThat(view.suggestion().bestTime().reason()).isEqualTo(GoodTimeReason.OFFER_EXPIRING_SOON.name());
                assertThat(view.suggestion().bestTime().windowEndsOn()).isEqualTo(windowEnd);
                assertThat(view.suggestion().bestCard()).isNull();
            })
            .verifyComplete();

        verify(repository).insertFavourite("sub-1", 10L, NOW);
    }

    @Test
    void listFavourites_maps_rows_with_suggestions_and_tolerates_timing_errors() {
        FavouriteOfferRow first = new FavouriteOfferRow(1L, 10L, CREATED_AT, offer(10L, "90.00", "100.00", null, null));
        FavouriteOfferRow second = new FavouriteOfferRow(2L, 20L, CREATED_AT.plusSeconds(60), offer(20L, "90.00", "100.00", null, null));
        when(repository.listFavourites("sub-1")).thenReturn(Flux.just(first, second));
        when(timingService.answerForOffer(10L)).thenReturn(Mono.just(timing(10L, TimingAnswer.BUY_NOW, null)));
        when(timingService.answerForOffer(20L)).thenReturn(Mono.error(new IllegalStateException("timing failure")));
        when(repository.nearestUpcomingWindowEnd(10L, TODAY)).thenReturn(Mono.empty());
        when(repository.nearestUpcomingWindowEnd(20L, TODAY)).thenReturn(Mono.empty());
        when(repository.findBestCardMatch("sub-1", 10L)).thenReturn(
            Mono.just(new CardMatchRow(7L, "SNB", "Alfursan", "MASTERCARD", "CREDIT", "GOLD", "Travel", "NETWORK_MATCH"))
        );
        when(repository.findBestCardMatch("sub-1", 20L)).thenReturn(Mono.empty());

        StepVerifier.create(service.listFavourites("sub-1").collectList())
            .assertNext(views -> {
                assertThat(views).hasSize(2);
                assertThat(views.get(0).offerId()).isEqualTo(10L);
                assertThat(views.get(0).suggestion().bestTime().reason()).isEqualTo(GoodTimeReason.TIMING_BUY_NOW.name());
                assertThat(views.get(0).suggestion().bestCard().matchKind()).isEqualTo("NETWORK_MATCH");
                assertThat(views.get(1).offerId()).isEqualTo(20L);
                assertThat(views.get(1).suggestion().bestTime().verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN.name());
                assertThat(views.get(1).suggestion().bestTime().reason()).isEqualTo(GoodTimeReason.NO_SIGNAL.name());
                assertThat(views.get(1).suggestion().bestCard()).isNull();
            })
            .verifyComplete();
    }

    @Test
    void upsertInterest_rejects_negative_target_price() {
        UpsertInterestRequest request = new UpsertInterestRequest(new BigDecimal("-0.01"), null);

        StepVerifier.create(service.upsertInterest("sub-1", 10L, request))
            .expectErrorSatisfies(error -> assertStatus(error, HttpStatus.BAD_REQUEST, "targetPrice must not be negative"))
            .verify();

        verifyNoInteractions(repository, timingService);
    }

    @Test
    void upsertInterest_rejects_missing_or_non_positive_offer_id() {
        for (Long offerId : new Long[] { null, 0L, -1L }) {
            StepVerifier.create(service.upsertInterest("sub-1", offerId, null))
                .expectErrorSatisfies(error -> assertStatus(error, HttpStatus.BAD_REQUEST, "offerId must be positive"))
                .verify();
        }
        verifyNoInteractions(repository, timingService);
    }

    @Test
    void upsertInterest_unknown_offer_fails_not_found() {
        when(repository.offerExists(999L)).thenReturn(Mono.just(false));

        StepVerifier.create(service.upsertInterest("sub-1", 999L, new UpsertInterestRequest(null, null)))
            .expectErrorSatisfies(error -> assertStatus(error, HttpStatus.NOT_FOUND, "Unknown offer"))
            .verify();

        verify(repository, never()).upsertInterest(anyString(), anyLong(), any(), any(), any());
        verifyNoInteractions(timingService);
    }

    @Test
    void upsertInterest_accepts_null_request_as_expression_of_interest() {
        when(repository.offerExists(10L)).thenReturn(Mono.just(true));
        when(repository.upsertInterest("sub-1", 10L, null, null, NOW)).thenReturn(Mono.just(7L));
        OfferInterestRow row = new OfferInterestRow(7L, 10L, null, null, CREATED_AT, UPDATED_AT, offer(10L, "90.00", "100.00", null, null));
        when(repository.findInterest("sub-1", 10L)).thenReturn(Mono.just(row));
        when(timingService.answerForOffer(10L)).thenReturn(Mono.just(timing(10L, TimingAnswer.WAIT_UNTIL, TODAY.plusDays(14))));
        when(repository.nearestUpcomingWindowEnd(10L, TODAY)).thenReturn(Mono.empty());
        when(repository.findBestCardMatch("sub-1", 10L)).thenReturn(Mono.empty());

        StepVerifier.create(service.upsertInterest("sub-1", 10L, null))
            .assertNext(view -> {
                assertThat(view.id()).isEqualTo(7L);
                assertThat(view.offerId()).isEqualTo(10L);
                assertThat(view.targetPrice()).isNull();
                assertThat(view.targetDate()).isNull();
                assertThat(view.createdAt()).isEqualTo(CREATED_AT);
                assertThat(view.updatedAt()).isEqualTo(UPDATED_AT);
                assertThat(view.offer().id()).isEqualTo(10L);
                assertThat(view.suggestion().bestTime().verdict()).isEqualTo(GoodTimeVerdict.WAIT.name());
                assertThat(view.suggestion().bestTime().reason()).isEqualTo(GoodTimeReason.TIMING_WAIT.name());
                assertThat(view.suggestion().bestTime().waitUntil()).isEqualTo(TODAY.plusDays(14));
                assertThat(view.suggestion().bestCard()).isNull();
            })
            .verifyComplete();

        verify(repository).upsertInterest("sub-1", 10L, null, null, NOW);
    }

    @Test
    void upsertInterest_passes_targets_through_and_maps_view() {
        BigDecimal targetPrice = new BigDecimal("59.00");
        LocalDate targetDate = LocalDate.of(2027, 2, 1);
        when(repository.offerExists(10L)).thenReturn(Mono.just(true));
        when(repository.upsertInterest("sub-1", 10L, targetPrice, targetDate, NOW)).thenReturn(Mono.just(8L));
        OfferInterestRow row = new OfferInterestRow(
            8L,
            10L,
            targetPrice,
            targetDate,
            CREATED_AT,
            UPDATED_AT,
            offer(10L, "90.00", "100.00", null, null)
        );
        when(repository.findInterest("sub-1", 10L)).thenReturn(Mono.just(row));
        when(timingService.answerForOffer(10L)).thenReturn(Mono.empty());
        when(repository.nearestUpcomingWindowEnd(10L, TODAY)).thenReturn(Mono.empty());
        when(repository.findBestCardMatch("sub-1", 10L)).thenReturn(Mono.empty());

        StepVerifier.create(service.upsertInterest("sub-1", 10L, new UpsertInterestRequest(targetPrice, targetDate)))
            .assertNext(view -> {
                assertThat(view.id()).isEqualTo(8L);
                assertThat(view.targetPrice()).isEqualByComparingTo("59.00");
                assertThat(view.targetDate()).isEqualTo(targetDate);
                assertThat(view.suggestion().bestTime().verdict()).isEqualTo(GoodTimeVerdict.UNKNOWN.name());
                assertThat(view.suggestion().bestTime().reason()).isEqualTo(GoodTimeReason.NO_SIGNAL.name());
            })
            .verifyComplete();

        verify(repository).upsertInterest("sub-1", 10L, targetPrice, targetDate, NOW);
    }

    @Test
    void listInterests_maps_rows_with_suggestion() {
        OfferInterestRow row = new OfferInterestRow(
            3L,
            10L,
            new BigDecimal("59.00"),
            LocalDate.of(2027, 2, 1),
            CREATED_AT,
            UPDATED_AT,
            offer(10L, "90.00", "100.00", null, null)
        );
        when(repository.listInterests("sub-1")).thenReturn(Flux.just(row));
        when(timingService.answerForOffer(10L)).thenReturn(Mono.just(timing(10L, TimingAnswer.BUY_NOW, null)));
        when(repository.nearestUpcomingWindowEnd(10L, TODAY)).thenReturn(Mono.empty());
        when(repository.findBestCardMatch("sub-1", 10L)).thenReturn(
            Mono.just(new CardMatchRow(7L, "SNB", "Alfursan", "MASTERCARD", "CREDIT", "GOLD", "Travel", "TYPE_MATCH"))
        );

        StepVerifier.create(service.listInterests("sub-1"))
            .assertNext(view -> {
                assertThat(view.id()).isEqualTo(3L);
                assertThat(view.offerId()).isEqualTo(10L);
                assertThat(view.suggestion().bestTime().reason()).isEqualTo(GoodTimeReason.TIMING_BUY_NOW.name());
                assertThat(view.suggestion().bestCard().matchKind()).isEqualTo("TYPE_MATCH");
            })
            .verifyComplete();
    }

    @Test
    void removeFavourite_delegates_and_completes() {
        when(repository.removeFavourite("sub-1", 10L)).thenReturn(Mono.just(true));

        StepVerifier.create(service.removeFavourite("sub-1", 10L)).verifyComplete();

        verify(repository).removeFavourite("sub-1", 10L);
    }

    @Test
    void removeFavourite_missing_row_is_idempotent() {
        when(repository.removeFavourite("sub-1", 10L)).thenReturn(Mono.just(false));

        StepVerifier.create(service.removeFavourite("sub-1", 10L)).verifyComplete();

        verify(repository).removeFavourite("sub-1", 10L);
    }

    @Test
    void removeFavourite_rejects_missing_offer_id() {
        StepVerifier.create(service.removeFavourite("sub-1", null))
            .expectErrorSatisfies(error -> assertStatus(error, HttpStatus.BAD_REQUEST, "offerId must be positive"))
            .verify();
        verifyNoInteractions(repository);
    }

    @Test
    void removeInterest_delegates_and_completes() {
        when(repository.removeInterest("sub-1", 10L)).thenReturn(Mono.just(true));

        StepVerifier.create(service.removeInterest("sub-1", 10L)).verifyComplete();

        verify(repository).removeInterest("sub-1", 10L);
    }

    @Test
    void removeInterest_rejects_non_positive_offer_id() {
        StepVerifier.create(service.removeInterest("sub-1", 0L))
            .expectErrorSatisfies(error -> assertStatus(error, HttpStatus.BAD_REQUEST, "offerId must be positive"))
            .verify();
        verifyNoInteractions(repository);
    }

    private static void assertStatus(Throwable error, HttpStatus status, String reason) {
        assertThat(error).isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
            assertThat(ex.getStatusCode().value()).isEqualTo(status.value());
            assertThat(ex.getReason()).isEqualTo(reason);
        });
    }

    private static OfferCardRow offer(Long offerId, String price, String originalPrice, String benefitType, BigDecimal benefitValue) {
        return new OfferCardRow(
            offerId,
            "Title " + offerId,
            "عنوان " + offerId,
            "Merchant " + offerId,
            "تاجر " + offerId,
            new BigDecimal(price),
            new BigDecimal(originalPrice),
            "SAR",
            "https://example.test/offers/" + offerId,
            "ACTIVE",
            benefitType,
            benefitValue
        );
    }

    private static TimingAnswerView timing(Long offerId, TimingAnswer answer, LocalDate waitUntil) {
        return new TimingAnswerView(offerId, answer, waitUntil, TimingReasonCode.NO_SIGNAL, null, null, null, null, TODAY);
    }
}
