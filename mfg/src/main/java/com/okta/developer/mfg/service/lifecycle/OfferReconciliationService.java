package com.okta.developer.mfg.service.lifecycle;

import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.LifecycleLockRepository;
import com.okta.developer.mfg.repository.OfferLifecycleRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

/**
 * Materializes lifecycle state that reads would otherwise only infer: expires ACTIVE offers whose windows have all
 * passed and stamps withdrawn offers that still lack a withdrawal timestamp.
 *
 * <p>Reconciliation holds the same {@link LifecycleLockRepository#IMPORT_LOCK_KEY import lock} as
 * {@code OfferImportService}, so its status flips and stamps never race an admin, CLI or scheduled import.
 */
@Service
public class OfferReconciliationService {

    private final OfferLifecycleRepository lifecycle;
    private final TransactionalOperator tx;
    private final LifecycleLockRepository locks;

    public OfferReconciliationService(
        OfferLifecycleRepository lifecycle,
        TransactionalOperator tx,
        LifecycleLockRepository locks
    ) {
        this.lifecycle = lifecycle;
        this.tx = tx;
        this.locks = locks;
    }

    /**
     * Expires past-window offers with an ACTIVE to EXPIRED history entry and stamps unstamped withdrawals, all in
     * one transaction, so a status flip never exists without its history row. Holds the import lock across the
     * transaction and releases it on completion, error or cancellation.
     */
    public Mono<ReconciliationReport> reconcile(Instant now) {
        return Mono.usingWhen(
            locks.acquire(LifecycleLockRepository.IMPORT_LOCK_KEY),
            lock ->
                tx.transactional(
                    lifecycle
                        .expireOffersWithAllWindowsPast(now)
                        .flatMap(offerId ->
                            lifecycle.appendStatusHistory(
                                offerId,
                                OfferStatus.ACTIVE,
                                OfferStatus.EXPIRED,
                                OfferLifecycleRepository.REASON_WINDOWS_EXPIRED,
                                now
                            )
                            .thenReturn(offerId)
                        )
                        .count()
                        .flatMap(expired ->
                            lifecycle
                                .stampWithdrawnAt(now)
                                .map(stamped -> new ReconciliationReport(Math.toIntExact(expired), stamped))
                        )
                ),
            locks::release,
            (handle, error) -> locks.release(handle),
            locks::release
        );
    }
}
