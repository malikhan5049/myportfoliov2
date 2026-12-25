package com.okta.developer.mfg.service.ledger;

import com.okta.developer.mfg.repository.MeOccasionRepository;
import com.okta.developer.mfg.repository.MeOccasionRepository.OccasionRow;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * User-owned planned occasions, persisted as {@code commitment} rows with {@code kind = 'OCCASION'}. The caller
 * resolves the identity; this service validates input, maps calendar dates to UTC end-of-day deadlines and maps rows
 * to API views.
 */
@Service
public class OccasionService {

    private static final int MAX_TITLE_LENGTH = 160;

    private final MeOccasionRepository repository;
    private final TransactionalOperator tx;

    public OccasionService(MeOccasionRepository repository, TransactionalOperator tx) {
        this.repository = repository;
        this.tx = tx;
    }

    public Flux<OccasionView> list(String userKey, LocalDate from, LocalDate to) {
        if ((from == null) != (to == null)) {
            return Flux.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "from and to must both be provided"));
        }
        Instant fromInclusive = from == null ? null : from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toExclusive = to == null ? null : to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        return repository.list(userKey, fromInclusive, toExclusive).map(OccasionService::toView);
    }

    public Mono<OccasionView> create(String userKey, OccasionRequest request) {
        Mono<Void> invalid = validate(request);
        if (invalid != null) {
            return invalid.then(Mono.error(new IllegalStateException("unreachable")));
        }
        Instant startsAt = Instant.now();
        Instant deadline = deadlineOf(request.date());
        String title = request.title().trim();
        return repository.insert(userKey, title, startsAt, deadline, request.city(), request.budgetAmount()).map(OccasionService::toView);
    }

    public Mono<OccasionView> update(String userKey, Long id, OccasionRequest request) {
        Mono<Void> invalid = validate(request);
        if (invalid != null) {
            return invalid.then(Mono.error(new IllegalStateException("unreachable")));
        }
        Instant deadline = deadlineOf(request.date());
        String title = request.title().trim();
        return repository
            .update(id, userKey, title, deadline, request.city(), request.budgetAmount())
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Occasion not found")))
            .map(OccasionService::toView);
    }

    public Mono<Void> delete(String userKey, Long id) {
        Mono<Void> deleteInTransaction = repository
            .deleteItemsForOccasion(id, userKey)
            .then(repository.deleteOccasion(id, userKey))
            .flatMap(deleted -> {
                if (deleted == null || deleted == 0L) {
                    return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Occasion not found"));
                }
                return Mono.empty();
            });
        return tx.transactional(deleteInTransaction);
    }

    /** Returns an error Mono when the request is invalid, or {@code null} when it is valid. */
    private static Mono<Void> validate(OccasionRequest request) {
        if (request == null) {
            return badRequest("Request body is required");
        }
        if (request.title() == null || request.title().isBlank()) {
            return badRequest("title is required");
        }
        if (request.title().trim().length() > MAX_TITLE_LENGTH) {
            return badRequest("title must be at most 160 characters");
        }
        if (request.date() == null) {
            return badRequest("date is required");
        }
        if (request.budgetAmount() != null && request.budgetAmount().compareTo(BigDecimal.ZERO) < 0) {
            return badRequest("budgetAmount must not be negative");
        }
        return null;
    }

    private static <T> Mono<T> badRequest(String message) {
        return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, message));
    }

    private static Instant deadlineOf(LocalDate date) {
        return date.atTime(23, 59, 59).toInstant(ZoneOffset.UTC);
    }

    private static OccasionView toView(OccasionRow row) {
        LocalDate date = row.deadline() == null ? null : row.deadline().atZone(ZoneOffset.UTC).toLocalDate();
        return new OccasionView(row.id(), row.title(), date, row.city(), row.budgetAmount());
    }
}
