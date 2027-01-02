package com.okta.developer.mfg.service.me;

import com.okta.developer.mfg.repository.MeFavouriteRepository;
import com.okta.developer.mfg.repository.MeFavouriteRepository.CardMatchRow;
import com.okta.developer.mfg.repository.MeFavouriteRepository.FavouriteOfferRow;
import com.okta.developer.mfg.repository.MeFavouriteRepository.OfferCardRow;
import com.okta.developer.mfg.repository.MeFavouriteRepository.OfferInterestRow;
import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.GoodTime;
import com.okta.developer.mfg.service.me.FavouriteSuggestionRules.OfferSnapshot;
import com.okta.developer.mfg.service.timing.TimingAnswerView;
import com.okta.developer.mfg.service.timing.TimingService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Favourites and watched-interest operations for a signed-in subject. Identity is resolved by the caller; this
 * service validates the request, loads suggestion inputs (timing, upcoming window end, best card match) and maps
 * repository rows to API views. Suggestion dates use the {@code Asia/Riyadh} calendar to match {@code TimingRules}.
 */
@Service
public class FavouriteService {

    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");
    private static final String UNKNOWN_OFFER = "Unknown offer";

    private final MeFavouriteRepository repository;
    private final TimingService timingService;
    private final FavouriteSuggestionRules suggestionRules;
    private final Clock clock;

    public FavouriteService(
        MeFavouriteRepository repository,
        TimingService timingService,
        FavouriteSuggestionRules suggestionRules,
        Clock clock
    ) {
        this.repository = repository;
        this.timingService = timingService;
        this.suggestionRules = suggestionRules;
        this.clock = clock;
    }

    public Flux<FavouriteView> listFavourites(String userKey) {
        return repository
            .listFavourites(userKey)
            .concatMap(row -> suggestionFor(userKey, toOfferCardView(row.offer())).map(suggestion -> toFavouriteView(row, suggestion)));
    }

    public Mono<FavouriteView> addFavourite(String userKey, Long offerId) {
        if (offerId == null || offerId <= 0) {
            return badRequest("offerId must be positive");
        }
        return repository
            .offerExists(offerId)
            .flatMap(exists -> {
                if (!exists) {
                    return Mono.<Long>error(new ResponseStatusException(HttpStatus.NOT_FOUND, UNKNOWN_OFFER));
                }
                return repository.insertFavourite(userKey, offerId, clock.instant());
            })
            .flatMap(id -> repository.findFavourite(userKey, offerId))
            .flatMap(row -> suggestionFor(userKey, toOfferCardView(row.offer())).map(suggestion -> toFavouriteView(row, suggestion)));
    }

    public Mono<Void> removeFavourite(String userKey, Long offerId) {
        if (offerId == null || offerId <= 0) {
            return badRequest("offerId must be positive");
        }
        return repository.removeFavourite(userKey, offerId).then();
    }

    public Flux<OfferInterestView> listInterests(String userKey) {
        return repository
            .listInterests(userKey)
            .concatMap(row -> suggestionFor(userKey, toOfferCardView(row.offer())).map(suggestion -> toInterestView(row, suggestion)));
    }

    public Mono<OfferInterestView> upsertInterest(String userKey, Long offerId, UpsertInterestRequest request) {
        if (offerId == null || offerId <= 0) {
            return badRequest("offerId must be positive");
        }
        BigDecimal targetPrice = request == null ? null : request.targetPrice();
        LocalDate targetDate = request == null ? null : request.targetDate();
        if (targetPrice != null && targetPrice.compareTo(BigDecimal.ZERO) < 0) {
            return badRequest("targetPrice must not be negative");
        }
        return repository
            .offerExists(offerId)
            .flatMap(exists -> {
                if (!exists) {
                    return Mono.<Long>error(new ResponseStatusException(HttpStatus.NOT_FOUND, UNKNOWN_OFFER));
                }
                return repository.upsertInterest(userKey, offerId, targetPrice, targetDate, clock.instant());
            })
            .flatMap(id -> repository.findInterest(userKey, offerId))
            .flatMap(row -> suggestionFor(userKey, toOfferCardView(row.offer())).map(suggestion -> toInterestView(row, suggestion)));
    }

    public Mono<Void> removeInterest(String userKey, Long offerId) {
        if (offerId == null || offerId <= 0) {
            return badRequest("offerId must be positive");
        }
        return repository.removeInterest(userKey, offerId).then();
    }

    private Mono<SuggestionView> suggestionFor(String userKey, OfferCardView offer) {
        Long offerId = offer.id();
        LocalDate today = today();
        Mono<Optional<TimingAnswerView>> timing = timingService
            .answerForOffer(offerId)
            .map(Optional::of)
            .defaultIfEmpty(Optional.empty())
            .onErrorResume(error -> Mono.just(Optional.empty()));
        Mono<Optional<LocalDate>> windowEndsOn = repository
            .nearestUpcomingWindowEnd(offerId, today)
            .map(Optional::of)
            .defaultIfEmpty(Optional.empty());
        Mono<Optional<CardMatchRow>> bestCard = repository
            .findBestCardMatch(userKey, offerId)
            .map(Optional::of)
            .defaultIfEmpty(Optional.empty());
        return Mono.zip(timing, windowEndsOn, bestCard).map(tuple -> {
            TimingAnswerView timingView = tuple.getT1().orElse(null);
            LocalDate windowEnd = tuple.getT2().orElse(null);
            CardMatchRow cardMatch = tuple.getT3().orElse(null);
            GoodTime goodTime = suggestionRules.evaluate(
                new OfferSnapshot(offer.status(), offer.price(), offer.originalPrice(), offer.benefitType(), offer.benefitValue()),
                timingView,
                windowEnd,
                today
            );
            GoodTimeView goodTimeView = new GoodTimeView(
                goodTime.goodTimeNow(),
                goodTime.verdict().name(),
                goodTime.reason().name(),
                goodTime.waitUntil(),
                goodTime.windowEndsOn()
            );
            CardSuggestionView cardView =
                cardMatch == null
                    ? null
                    : new CardSuggestionView(
                          cardMatch.cardProductId(),
                          cardMatch.issuer(),
                          cardMatch.name(),
                          cardMatch.network(),
                          cardMatch.type(),
                          cardMatch.tier(),
                          cardMatch.label(),
                          cardMatch.matchKind()
                      );
            return new SuggestionView(goodTimeView, cardView);
        });
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), RIYADH);
    }

    private static <T> Mono<T> badRequest(String message) {
        return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, message));
    }

    private static OfferCardView toOfferCardView(OfferCardRow row) {
        return new OfferCardView(
            row.id(),
            row.titleEn(),
            row.titleAr(),
            row.merchantNameEn(),
            row.merchantNameAr(),
            row.price(),
            row.originalPrice(),
            row.currency(),
            row.deepLink(),
            row.status(),
            row.benefitType(),
            row.benefitValue()
        );
    }

    private static FavouriteView toFavouriteView(FavouriteOfferRow row, SuggestionView suggestion) {
        return new FavouriteView(row.id(), row.offerId(), row.createdAt(), toOfferCardView(row.offer()), suggestion);
    }

    private static OfferInterestView toInterestView(OfferInterestRow row, SuggestionView suggestion) {
        return new OfferInterestView(
            row.id(),
            row.offerId(),
            row.targetPrice(),
            row.targetDate(),
            row.createdAt(),
            row.updatedAt(),
            toOfferCardView(row.offer()),
            suggestion
        );
    }

    public record FavouriteView(Long id, Long offerId, Instant createdAt, OfferCardView offer, SuggestionView suggestion) {}

    public record OfferInterestView(
        Long id,
        Long offerId,
        BigDecimal targetPrice,
        LocalDate targetDate,
        Instant createdAt,
        Instant updatedAt,
        OfferCardView offer,
        SuggestionView suggestion
    ) {}

    public record OfferCardView(
        Long id,
        String titleEn,
        String titleAr,
        String merchantNameEn,
        String merchantNameAr,
        BigDecimal price,
        BigDecimal originalPrice,
        String currency,
        String deepLink,
        String status,
        String benefitType,
        BigDecimal benefitValue
    ) {}

    public record SuggestionView(GoodTimeView bestTime, CardSuggestionView bestCard) {}

    public record GoodTimeView(boolean goodTimeNow, String verdict, String reason, LocalDate waitUntil, LocalDate windowEndsOn) {}

    public record CardSuggestionView(
        Long cardProductId,
        String issuer,
        String name,
        String network,
        String type,
        String tier,
        String label,
        String matchKind
    ) {}

    public record UpsertInterestRequest(BigDecimal targetPrice, LocalDate targetDate) {}
}
