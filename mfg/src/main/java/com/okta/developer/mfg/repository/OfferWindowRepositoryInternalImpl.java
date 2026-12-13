package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.OfferWindow;
import java.util.List;
import java.util.Map;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.r2dbc.dialect.R2dbcDialect;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC custom repository implementation for the OfferWindow entity.
 */
@SuppressWarnings("unused")
class OfferWindowRepositoryInternalImpl extends AbstractR2dbcRepository<OfferWindow, Long> implements OfferWindowRepositoryInternal {

    private static final String SELECT_WITH_RELATIONS_SQL = "SELECT e.* FROM offer_window e";

    // The clients sort by the related entity display field, with the entity id as secondary sort.
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(Map.entry("id", "e.id"), Map.entry("offer.id", "e.offer_id"));

    public OfferWindowRepositoryInternalImpl(R2dbcEntityTemplate template, R2dbcConverter converter, R2dbcDialect dialect) {
        super(OfferWindow.class, template, converter, dialect);
    }

    @Override
    protected String selectWithRelationsSql() {
        return SELECT_WITH_RELATIONS_SQL;
    }

    @Override
    protected Map<String, String> sortColumns() {
        return SORT_COLUMNS;
    }

    @Override
    protected Mono<List<OfferWindow>> populateRelationships(List<OfferWindow> entities) {
        reference(entities, OfferWindow::getOfferId, Offer::new, Offer::setId, OfferWindow::setOffer);
        return Mono.just(entities);
    }
}
