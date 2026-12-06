package com.okta.developer.payments.repository;

import com.okta.developer.payments.domain.Payment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the Payment entity.
 */
@SuppressWarnings("unused")
@Repository
public interface PaymentRepository extends R2dbcRepository<Payment, Long> {
    Flux<Payment> findAllBy(Pageable pageable);
}
