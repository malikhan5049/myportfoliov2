package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Offer;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the Offer entity.
 */
@SuppressWarnings("unused")
@Repository
public interface OfferRepository extends ReactiveCrudRepository<Offer, Long>, OfferRepositoryInternal {
    Flux<Offer> findAllBy(Pageable pageable);

    @Query("SELECT * FROM offer entity WHERE entity.merchant_id = :id")
    Flux<Offer> findByMerchant(Long id);

    @Query("SELECT * FROM offer entity WHERE entity.merchant_id IS NULL")
    Flux<Offer> findAllWhereMerchantIsNull();

    @Query("SELECT * FROM offer entity WHERE entity.branch_id = :id")
    Flux<Offer> findByBranch(Long id);

    @Query("SELECT * FROM offer entity WHERE entity.branch_id IS NULL")
    Flux<Offer> findAllWhereBranchIsNull();

    @Override
    <S extends Offer> Mono<S> save(S entity);

    @Override
    Flux<Offer> findAll();

    @Override
    Mono<Offer> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface OfferRepositoryInternal {
    Flux<Offer> findAllBy(Pageable pageable);

    Flux<Offer> findAll();

    Mono<Offer> findById(Long id);
}
