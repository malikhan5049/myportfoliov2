package com.okta.developer.mfg.service.me;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.MeProfileRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * User-owned profile operations. Identity is resolved by the caller; this service validates the request and maps
 * repository rows to API views.
 */
@Service
public class MeProfileService {

    private final MeProfileRepository profileRepository;

    public MeProfileService(MeProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    public Flux<UserCardView> listCards(String userKey) {
        return profileRepository.listCards(userKey).map(MeProfileService::toUserCardView);
    }

    public Mono<UserCardView> createCard(String userKey, CreateUserCardRequest request) {
        if (request == null || request.cardProductId() == null) {
            return badRequest("cardProductId is required");
        }
        return profileRepository
            .cardProductExists(request.cardProductId())
            .flatMap(exists -> {
                if (!exists) {
                    return Mono.<MeProfileRepository.UserCardRow>error(
                        new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown card product")
                    );
                }
                return profileRepository.insertCard(userKey, request.cardProductId(), request.label());
            })
            .map(MeProfileService::toUserCardView);
    }

    public Flux<PreferenceSignalView> listPreferences(String userKey) {
        return profileRepository.listPreferences(userKey).map(MeProfileService::toPreferenceSignalView);
    }

    public Mono<PreferenceSignalView> createPreference(String userKey, PreferenceSignalRequest request) {
        if (request == null) {
            return badRequest("Preference signal body is required");
        }
        boolean hasAttribute = request.attribute() != null && !request.attribute().isBlank();
        if (request.category() == null && request.merchantId() == null && !hasAttribute) {
            return badRequest("At least one of category, merchantId or attribute is required");
        }
        String category = request.category() == null ? null : request.category().name();
        return profileRepository
            .insertPreference(
                userKey,
                category,
                request.merchantId(),
                request.attribute(),
                request.weight(),
                Instant.now()
            )
            .map(MeProfileService::toPreferenceSignalView);
    }

    public Flux<BudgetEnvelopeView> listEnvelopes(String userKey) {
        return profileRepository.listEnvelopes(userKey).map(MeProfileService::toBudgetEnvelopeView);
    }

    public Mono<BudgetEnvelopeView> createEnvelope(String userKey, UpsertEnvelopeRequest request) {
        if (request == null || request.category() == null) {
            return badRequest("category is required");
        }
        if (request.periodStart() == null || request.periodEnd() == null) {
            return badRequest("periodStart and periodEnd are required");
        }
        if (!request.periodEnd().isAfter(request.periodStart())) {
            return badRequest("periodEnd must be after periodStart");
        }
        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return badRequest("amount must be positive");
        }
        return profileRepository
            .insertEnvelope(
                userKey,
                request.category().name(),
                request.periodStart(),
                request.periodEnd(),
                request.amount()
            )
            .map(MeProfileService::toBudgetEnvelopeView);
    }

    private static <T> Mono<T> badRequest(String message) {
        return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, message));
    }

    private static UserCardView toUserCardView(MeProfileRepository.UserCardRow row) {
        return new UserCardView(row.id(), row.cardProductId(), row.label());
    }

    private static PreferenceSignalView toPreferenceSignalView(MeProfileRepository.PreferenceSignalRow row) {
        return new PreferenceSignalView(
            row.id(),
            row.category() == null ? null : OfferCategory.valueOf(row.category()),
            row.merchantId(),
            row.attribute(),
            row.weight(),
            row.updatedAt()
        );
    }

    private static BudgetEnvelopeView toBudgetEnvelopeView(MeProfileRepository.BudgetEnvelopeRow row) {
        return new BudgetEnvelopeView(
            row.id(),
            OfferCategory.valueOf(row.category()),
            row.periodStart(),
            row.periodEnd(),
            row.amount()
        );
    }

    public record CreateUserCardRequest(Long cardProductId, String label) {}

    public record UserCardView(Long id, Long cardProductId, String label) {}

    public record PreferenceSignalRequest(OfferCategory category, Long merchantId, String attribute, Double weight) {}

    public record PreferenceSignalView(
        Long id,
        OfferCategory category,
        Long merchantId,
        String attribute,
        Double weight,
        Instant updatedAt
    ) {}

    public record UpsertEnvelopeRequest(OfferCategory category, Instant periodStart, Instant periodEnd, BigDecimal amount) {}

    public record BudgetEnvelopeView(Long id, OfferCategory category, Instant periodStart, Instant periodEnd, BigDecimal amount) {}
}
