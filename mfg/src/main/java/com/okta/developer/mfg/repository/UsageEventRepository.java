package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.UsageEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the UsageEvent entity.
 */
@SuppressWarnings("unused")
@Repository
public interface UsageEventRepository extends R2dbcRepository<UsageEvent, Long> {
    Flux<UsageEvent> findAllBy(Pageable pageable);
}
