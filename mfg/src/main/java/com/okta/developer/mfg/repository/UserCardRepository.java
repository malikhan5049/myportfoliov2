package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.UserCard;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC repository for the UserCard entity.
 */
@SuppressWarnings("unused")
@Repository
public interface UserCardRepository extends ReactiveCrudRepository<UserCard, Long>, UserCardRepositoryInternal {
    Flux<UserCard> findAllBy(Pageable pageable);

    @Query("SELECT * FROM user_card entity WHERE entity.card_product_id = :id")
    Flux<UserCard> findByCardProduct(Long id);

    @Query("SELECT * FROM user_card entity WHERE entity.card_product_id IS NULL")
    Flux<UserCard> findAllWhereCardProductIsNull();

    @Override
    <S extends UserCard> Mono<S> save(S entity);

    @Override
    Flux<UserCard> findAll();

    @Override
    Mono<UserCard> findById(Long id);

    @Override
    Mono<Void> deleteById(Long id);
}

interface UserCardRepositoryInternal {
    Flux<UserCard> findAllBy(Pageable pageable);

    Flux<UserCard> findAll();

    Mono<UserCard> findById(Long id);
}
