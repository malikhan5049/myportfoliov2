package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.CardProduct;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the CardProduct entity.
 */
@SuppressWarnings("unused")
@Repository
public interface CardProductRepository extends R2dbcRepository<CardProduct, Long> {
    Flux<CardProduct> findAllBy(Pageable pageable);
}
