package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.OfferWindow;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the OfferWindow entity.
 */
@SuppressWarnings("unused")
@Repository
public interface OfferWindowRepository extends ReactiveCrudRepository<OfferWindow, Long>, OfferWindowRepositoryInternal {
    Flux<OfferWindow> findAllBy(Pageable pageable);

    @Query("SELECT * FROM offer_window entity WHERE entity.offer_id = :id")
    Flux<OfferWindow> findByOffer(Long id);

    @Query("SELECT * FROM offer_window entity WHERE entity.offer_id IS NULL")
    Flux<OfferWindow> findAllWhereOfferIsNull();

    @Override
    <S extends OfferWindow> Mono<S> save(S entity);

    @Override
    Flux<OfferWindow> findAll();

    @Override
    Mono<OfferWindow> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface OfferWindowRepositoryInternal {
    Flux<OfferWindow> findAllBy(Pageable pageable);

    Flux<OfferWindow> findAll();

    Mono<OfferWindow> findById(Long id);
}
