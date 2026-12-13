package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.CommitmentItem;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the CommitmentItem entity.
 */
@SuppressWarnings("unused")
@Repository
public interface CommitmentItemRepository extends ReactiveCrudRepository<CommitmentItem, Long>, CommitmentItemRepositoryInternal {
    Flux<CommitmentItem> findAllBy(Pageable pageable);

    @Query("SELECT * FROM commitment_item entity WHERE entity.commitment_id = :id")
    Flux<CommitmentItem> findByCommitment(Long id);

    @Query("SELECT * FROM commitment_item entity WHERE entity.commitment_id IS NULL")
    Flux<CommitmentItem> findAllWhereCommitmentIsNull();

    @Query("SELECT * FROM commitment_item entity WHERE entity.offer_id = :id")
    Flux<CommitmentItem> findByOffer(Long id);

    @Query("SELECT * FROM commitment_item entity WHERE entity.offer_id IS NULL")
    Flux<CommitmentItem> findAllWhereOfferIsNull();

    @Override
    <S extends CommitmentItem> Mono<S> save(S entity);

    @Override
    Flux<CommitmentItem> findAll();

    @Override
    Mono<CommitmentItem> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface CommitmentItemRepositoryInternal {
    Flux<CommitmentItem> findAllBy(Pageable pageable);

    Flux<CommitmentItem> findAll();

    Mono<CommitmentItem> findById(Long id);
}
