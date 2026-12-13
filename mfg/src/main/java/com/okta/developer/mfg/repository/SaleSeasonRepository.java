package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.SaleSeason;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the SaleSeason entity.
 */
@SuppressWarnings("unused")
@Repository
public interface SaleSeasonRepository extends R2dbcRepository<SaleSeason, Long> {
    Flux<SaleSeason> findAllBy(Pageable pageable);
}
