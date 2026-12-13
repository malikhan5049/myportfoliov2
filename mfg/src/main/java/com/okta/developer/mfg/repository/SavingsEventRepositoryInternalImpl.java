package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.CommitmentItem;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.SavingsEvent;
import java.util.List;
import java.util.Map;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.r2dbc.dialect.R2dbcDialect;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC custom repository implementation for the SavingsEvent entity.
 */
@SuppressWarnings("unused")
class SavingsEventRepositoryInternalImpl extends AbstractR2dbcRepository<SavingsEvent, Long> implements SavingsEventRepositoryInternal {

    private static final String SELECT_WITH_RELATIONS_SQL = "SELECT e.* FROM savings_event e";

    // The clients sort by the related entity display field, with the entity id as secondary sort.
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
        Map.entry("id", "e.id"),
        Map.entry("commitmentItem.id", "e.commitment_item_id"),
        Map.entry("offer.id", "e.offer_id")
    );

    public SavingsEventRepositoryInternalImpl(R2dbcEntityTemplate template, R2dbcConverter converter, R2dbcDialect dialect) {
        super(SavingsEvent.class, template, converter, dialect);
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
    protected Mono<List<SavingsEvent>> populateRelationships(List<SavingsEvent> entities) {
        reference(entities, SavingsEvent::getCommitmentItemId, CommitmentItem::new, CommitmentItem::setId, SavingsEvent::setCommitmentItem);
        reference(entities, SavingsEvent::getOfferId, Offer::new, Offer::setId, SavingsEvent::setOffer);
        return Mono.just(entities);
    }
}
