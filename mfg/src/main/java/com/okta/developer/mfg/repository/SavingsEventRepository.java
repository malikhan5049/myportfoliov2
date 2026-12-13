package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.SavingsEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the SavingsEvent entity.
 */
@SuppressWarnings("unused")
@Repository
public interface SavingsEventRepository extends ReactiveCrudRepository<SavingsEvent, Long>, SavingsEventRepositoryInternal {
    Flux<SavingsEvent> findAllBy(Pageable pageable);

    @Query("SELECT * FROM savings_event entity WHERE entity.commitment_item_id = :id")
    Flux<SavingsEvent> findByCommitmentItem(Long id);

    @Query("SELECT * FROM savings_event entity WHERE entity.commitment_item_id IS NULL")
    Flux<SavingsEvent> findAllWhereCommitmentItemIsNull();

    @Query("SELECT * FROM savings_event entity WHERE entity.offer_id = :id")
    Flux<SavingsEvent> findByOffer(Long id);

    @Query("SELECT * FROM savings_event entity WHERE entity.offer_id IS NULL")
    Flux<SavingsEvent> findAllWhereOfferIsNull();

    @Override
    <S extends SavingsEvent> Mono<S> save(S entity);

    @Override
    Flux<SavingsEvent> findAll();

    @Override
    Mono<SavingsEvent> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface SavingsEventRepositoryInternal {
    Flux<SavingsEvent> findAllBy(Pageable pageable);

    Flux<SavingsEvent> findAll();

    Mono<SavingsEvent> findById(Long id);
}
