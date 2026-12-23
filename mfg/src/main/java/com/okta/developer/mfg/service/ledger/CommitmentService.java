package com.okta.developer.mfg.service.ledger;

import com.okta.developer.mfg.domain.enumeration.CommitmentKind;
import com.okta.developer.mfg.repository.MeCommitmentRepository;
import com.okta.developer.mfg.repository.MeCommitmentRepository.CommitmentItemRow;
import com.okta.developer.mfg.repository.MeCommitmentRepository.CommitmentRow;
import com.okta.developer.mfg.service.ledger.CommitmentViews.CommitmentItemView;
import com.okta.developer.mfg.service.ledger.CommitmentViews.CommitmentView;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * User-owned commitment operations. Identity is resolved by the caller; this service validates the request, checks
 * the referenced offer and maps repository rows to API views.
 */
@Service("meCommitmentService")
public class CommitmentService {

    private static final String STATUS_ACTIVE = "ACTIVE";

    private final MeCommitmentRepository repository;
    private final TransactionalOperator tx;

    public CommitmentService(MeCommitmentRepository repository, TransactionalOperator tx) {
        this.repository = repository;
        this.tx = tx;
    }

    public Flux<CommitmentView> list(String userKey) {
        return repository
            .listCommitments(userKey)
            .collectList()
            .flatMapMany(commitments -> {
                if (commitments.isEmpty()) {
                    return Flux.empty();
                }
                return repository
                    .listItems(userKey)
                    .collectList()
                    .flatMapMany(items -> {
                        Map<Long, List<CommitmentItemRow>> itemsByCommitment = items
                            .stream()
                            .collect(
                                Collectors.groupingBy(
                                    CommitmentItemRow::commitmentId,
                                    LinkedHashMap::new,
                                    Collectors.toList()
                                )
                            );
                        return Flux
                            .fromIterable(commitments)
                            .map(commitment ->
                                toView(
                                    commitment,
                                    itemsByCommitment
                                        .getOrDefault(commitment.id(), List.of())
                                        .stream()
                                        .map(CommitmentService::toItemView)
                                        .toList()
                                )
                            );
                    });
            });
    }

    public Mono<CommitmentView> create(String userKey, CreateCommitmentRequest request) {
        if (request == null || request.kind() == null) {
            return badRequest("kind is required");
        }
        if (isNegative(request.budgetAmount())) {
            return badRequest("budgetAmount must not be negative");
        }
        if (isNegative(request.plannedAmount())) {
            return badRequest("plannedAmount must not be negative");
        }

        Mono<Void> offerCheck = request.offerId() == null
            ? Mono.empty()
            : repository
                .offerExists(request.offerId())
                .flatMap(exists -> {
                    if (exists) {
                        return Mono.empty();
                    }
                    return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown offer"));
                });

        return offerCheck.then(Mono.defer(() -> tx.transactional(createInTransaction(userKey, request))));
    }

    private Mono<CommitmentView> createInTransaction(String userKey, CreateCommitmentRequest request) {
        Instant startsAt = Instant.now();
        return repository
            .insertCommitment(
                userKey,
                request.kind().name(),
                STATUS_ACTIVE,
                startsAt,
                request.deadline(),
                request.city(),
                request.budgetAmount()
            )
            .flatMap(commitment -> {
                if (request.offerId() == null) {
                    return Mono.just(toView(commitment, List.of()));
                }
                return repository
                    .insertItem(commitment.id(), request.offerId(), request.plannedAmount())
                    .map(item -> toView(commitment, List.of(toItemView(item))));
            });
    }

    private static boolean isNegative(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) < 0;
    }

    private static <T> Mono<T> badRequest(String message) {
        return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, message));
    }

    private static CommitmentView toView(CommitmentRow row, List<CommitmentItemView> items) {
        return new CommitmentView(
            row.id(),
            CommitmentKind.valueOf(row.kind()),
            row.status(),
            row.city(),
            row.budgetAmount(),
            row.startsAt(),
            row.deadline(),
            items
        );
    }

    private static CommitmentItemView toItemView(CommitmentItemRow row) {
        return new CommitmentItemView(
            row.id(),
            row.offerId(),
            row.plannedAmount(),
            row.outcome(),
            row.resolvedAt()
        );
    }

    public record CreateCommitmentRequest(
        @NotNull CommitmentKind kind,
        String city,
        BigDecimal budgetAmount,
        Instant deadline,
        Long offerId,
        BigDecimal plannedAmount
    ) {}
}
