package com.okta.developer.gateway.repository;

import com.okta.developer.gateway.domain.AppCard;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the AppCard entity.
 */
@SuppressWarnings("unused")
@Repository
public interface AppCardRepository extends R2dbcRepository<AppCard, Long> {
    Flux<AppCard> findAllBy(Pageable pageable);
}
