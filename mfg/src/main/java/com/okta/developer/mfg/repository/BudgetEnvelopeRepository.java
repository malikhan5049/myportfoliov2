package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.BudgetEnvelope;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the BudgetEnvelope entity.
 */
@SuppressWarnings("unused")
@Repository
public interface BudgetEnvelopeRepository extends R2dbcRepository<BudgetEnvelope, Long> {
    Flux<BudgetEnvelope> findAllBy(Pageable pageable);
}
