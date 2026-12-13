package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.EligibilityRule;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the EligibilityRule entity.
 */
@SuppressWarnings("unused")
@Repository
public interface EligibilityRuleRepository extends ReactiveCrudRepository<EligibilityRule, Long>, EligibilityRuleRepositoryInternal {
    Flux<EligibilityRule> findAllBy(Pageable pageable);

    @Query("SELECT * FROM eligibility_rule entity WHERE entity.offer_id = :id")
    Flux<EligibilityRule> findByOffer(Long id);

    @Query("SELECT * FROM eligibility_rule entity WHERE entity.offer_id IS NULL")
    Flux<EligibilityRule> findAllWhereOfferIsNull();

    @Query("SELECT * FROM eligibility_rule entity WHERE entity.card_product_id = :id")
    Flux<EligibilityRule> findByCardProduct(Long id);

    @Query("SELECT * FROM eligibility_rule entity WHERE entity.card_product_id IS NULL")
    Flux<EligibilityRule> findAllWhereCardProductIsNull();

    @Query("SELECT * FROM eligibility_rule entity WHERE entity.programme_id = :id")
    Flux<EligibilityRule> findByProgramme(Long id);

    @Query("SELECT * FROM eligibility_rule entity WHERE entity.programme_id IS NULL")
    Flux<EligibilityRule> findAllWhereProgrammeIsNull();

    @Override
    <S extends EligibilityRule> Mono<S> save(S entity);

    @Override
    Flux<EligibilityRule> findAll();

    @Override
    Mono<EligibilityRule> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface EligibilityRuleRepositoryInternal {
    Flux<EligibilityRule> findAllBy(Pageable pageable);

    Flux<EligibilityRule> findAll();

    Mono<EligibilityRule> findById(Long id);
}
