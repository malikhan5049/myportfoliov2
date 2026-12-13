package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Commitment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the Commitment entity.
 */
@SuppressWarnings("unused")
@Repository
public interface CommitmentRepository extends R2dbcRepository<Commitment, Long> {
    Flux<Commitment> findAllBy(Pageable pageable);
}
