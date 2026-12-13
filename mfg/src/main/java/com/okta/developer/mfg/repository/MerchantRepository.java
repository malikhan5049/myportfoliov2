package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Merchant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the Merchant entity.
 */
@SuppressWarnings("unused")
@Repository
public interface MerchantRepository extends R2dbcRepository<Merchant, Long> {
    Flux<Merchant> findAllBy(Pageable pageable);
}
