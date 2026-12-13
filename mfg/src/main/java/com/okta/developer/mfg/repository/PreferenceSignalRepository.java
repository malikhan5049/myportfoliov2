package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.PreferenceSignal;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the PreferenceSignal entity.
 */
@SuppressWarnings("unused")
@Repository
public interface PreferenceSignalRepository extends ReactiveCrudRepository<PreferenceSignal, Long>, PreferenceSignalRepositoryInternal {
    Flux<PreferenceSignal> findAllBy(Pageable pageable);

    @Query("SELECT * FROM preference_signal entity WHERE entity.merchant_id = :id")
    Flux<PreferenceSignal> findByMerchant(Long id);

    @Query("SELECT * FROM preference_signal entity WHERE entity.merchant_id IS NULL")
    Flux<PreferenceSignal> findAllWhereMerchantIsNull();

    @Override
    <S extends PreferenceSignal> Mono<S> save(S entity);

    @Override
    Flux<PreferenceSignal> findAll();

    @Override
    Mono<PreferenceSignal> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface PreferenceSignalRepositoryInternal {
    Flux<PreferenceSignal> findAllBy(Pageable pageable);

    Flux<PreferenceSignal> findAll();

    Mono<PreferenceSignal> findById(Long id);
}
