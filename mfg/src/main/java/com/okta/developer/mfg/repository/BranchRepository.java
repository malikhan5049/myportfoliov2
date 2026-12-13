package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Branch;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the Branch entity.
 */
@SuppressWarnings("unused")
@Repository
public interface BranchRepository extends ReactiveCrudRepository<Branch, Long>, BranchRepositoryInternal {
    Flux<Branch> findAllBy(Pageable pageable);

    @Query("SELECT * FROM branch entity WHERE entity.merchant_id = :id")
    Flux<Branch> findByMerchant(Long id);

    @Query("SELECT * FROM branch entity WHERE entity.merchant_id IS NULL")
    Flux<Branch> findAllWhereMerchantIsNull();

    @Override
    <S extends Branch> Mono<S> save(S entity);

    @Override
    Flux<Branch> findAll();

    @Override
    Mono<Branch> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface BranchRepositoryInternal {
    Flux<Branch> findAllBy(Pageable pageable);

    Flux<Branch> findAll();

    Mono<Branch> findById(Long id);
}
