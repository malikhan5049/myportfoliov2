package com.okta.developer.mfg.service.ledger;

import com.okta.developer.mfg.domain.enumeration.SavingsGrade;
import com.okta.developer.mfg.repository.LedgerRepository;
import com.okta.developer.mfg.repository.LedgerRepository.SavingsEventRow;
import com.okta.developer.mfg.repository.MeCommitmentRepository.CommitmentItemRow;
import com.okta.developer.mfg.service.ledger.CommitmentViews.CommitmentItemView;
import com.okta.developer.mfg.service.ledger.LedgerViews.ConfirmResponse;
import com.okta.developer.mfg.service.ledger.LedgerViews.CreditSummary;
import com.okta.developer.mfg.service.ledger.LedgerViews.LedgerResponse;
import com.okta.developer.mfg.service.ledger.LedgerViews.SavingsEventView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * Confirms commitment items idempotently and serves the signed-in user's savings ledger. A confirmation resolves the
 * item through a single conditional update; only a {@code USED} outcome writes one self-reported savings event, and
 * repeating the confirmation returns the stored item and event instead of writing another.
 */
@Service
public class ConfirmService {

    private static final Set<String> OUTCOMES = Set.of("USED", "NOT_USED", "LAPSED");
    private static final String OUTCOME_USED = "USED";
    private static final String GRADE_SELF_REPORTED = SavingsGrade.SELF_REPORTED.name();

    private final LedgerRepository repository;
    private final TransactionalOperator tx;

    public ConfirmService(LedgerRepository repository, TransactionalOperator tx) {
        this.repository = repository;
        this.tx = tx;
    }

    public Mono<ConfirmResponse> confirm(String subject, Long itemId, ConfirmItemRequest request) {
        if (request == null || request.outcome() == null || !OUTCOMES.contains(request.outcome())) {
            return Mono.error(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "outcome must be USED, NOT_USED or LAPSED")
            );
        }
        if (OUTCOME_USED.equals(request.outcome()) && !isPositive(request.amount())) {
            return Mono.error(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "amount must be greater than zero for USED")
            );
        }
        Instant now = Instant.now();
        return tx
            .transactional(confirmInTransaction(subject, itemId, request.outcome(), request.amount(), now))
            .onErrorResume(DuplicateKeyException.class, error ->
                resolvedResponse(subject, itemId).switchIfEmpty(Mono.error(error))
            );
    }

    public Mono<LedgerResponse> ledger(String subject) {
        Instant now = Instant.now();
        return repository
            .listSavingsEvents(subject)
            .map(ConfirmService::toEventView)
            .collectList()
            .map(events -> {
                BigDecimal total = events
                    .stream()
                    .map(SavingsEventView::amount)
                    .filter(amount -> amount != null)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
                CreditSummary credits = CreditPolicy.summarize(events, now);
                return new LedgerResponse(total, events, credits);
            });
    }

    private Mono<ConfirmResponse> confirmInTransaction(
        String subject,
        Long itemId,
        String outcome,
        BigDecimal amount,
        Instant now
    ) {
        return repository
            .confirmItem(subject, itemId, outcome, now)
            .flatMap(item -> {
                if (!OUTCOME_USED.equals(outcome)) {
                    return Mono.just(new ConfirmResponse(toItemView(item), null));
                }
                return repository
                    .insertSavingsEvent(subject, item.id(), item.offerId(), amount, GRADE_SELF_REPORTED, now)
                    .map(event -> new ConfirmResponse(toItemView(item), toEventView(event)));
            })
            .switchIfEmpty(Mono.defer(() -> resolvedResponse(subject, itemId)));
    }

    private Mono<ConfirmResponse> resolvedResponse(String subject, Long itemId) {
        return repository
            .findItemForUser(subject, itemId)
            .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Commitment item not found")))
            .flatMap(item ->
                repository
                    .findSavingsEventByCommitmentItemId(itemId)
                    .map(event -> new ConfirmResponse(toItemView(item), toEventView(event)))
                    .defaultIfEmpty(new ConfirmResponse(toItemView(item), null))
            );
    }

    private static boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private static CommitmentItemView toItemView(CommitmentItemRow row) {
        return new CommitmentItemView(row.id(), row.offerId(), row.plannedAmount(), row.outcome(), row.resolvedAt());
    }

    private static SavingsEventView toEventView(SavingsEventRow row) {
        return new SavingsEventView(
            row.id(),
            row.commitmentItemId(),
            row.offerId(),
            row.amount(),
            SavingsGrade.valueOf(row.grade()),
            row.occurredAt()
        );
    }

    public record ConfirmItemRequest(String outcome, BigDecimal amount) {}
}
