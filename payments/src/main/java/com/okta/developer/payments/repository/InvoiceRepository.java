package com.okta.developer.payments.repository;

import com.okta.developer.payments.domain.Invoice;
import org.springframework.data.domain.Pageable;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

/**
 * Spring Data R2DBC repository for the Invoice entity.
 */
@SuppressWarnings("unused")
@Repository
public interface InvoiceRepository extends R2dbcRepository<Invoice, Long> {
    Flux<Invoice> findAllBy(Pageable pageable);
}
