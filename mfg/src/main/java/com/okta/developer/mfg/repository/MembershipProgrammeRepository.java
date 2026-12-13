package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.MembershipProgramme;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the MembershipProgramme entity.
 */
@SuppressWarnings("unused")
@Repository
public interface MembershipProgrammeRepository extends R2dbcRepository<MembershipProgramme, Long> {
    Flux<MembershipProgramme> findAllBy(Pageable pageable);
}
