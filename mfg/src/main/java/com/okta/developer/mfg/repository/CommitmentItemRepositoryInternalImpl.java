package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Commitment;
import com.okta.developer.mfg.domain.CommitmentItem;
import com.okta.developer.mfg.domain.Offer;
import java.util.List;
import java.util.Map;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.r2dbc.dialect.R2dbcDialect;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC custom repository implementation for the CommitmentItem entity.
 */
@SuppressWarnings("unused")
class CommitmentItemRepositoryInternalImpl
    extends AbstractR2dbcRepository<CommitmentItem, Long>
    implements CommitmentItemRepositoryInternal
{

    private static final String SELECT_WITH_RELATIONS_SQL = "SELECT e.* FROM commitment_item e";

    // The clients sort by the related entity display field, with the entity id as secondary sort.
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
        Map.entry("id", "e.id"),
        Map.entry("commitment.id", "e.commitment_id"),
        Map.entry("offer.id", "e.offer_id")
    );

    public CommitmentItemRepositoryInternalImpl(R2dbcEntityTemplate template, R2dbcConverter converter, R2dbcDialect dialect) {
        super(CommitmentItem.class, template, converter, dialect);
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
    protected Mono<List<CommitmentItem>> populateRelationships(List<CommitmentItem> entities) {
        reference(entities, CommitmentItem::getCommitmentId, Commitment::new, Commitment::setId, CommitmentItem::setCommitment);
        reference(entities, CommitmentItem::getOfferId, Offer::new, Offer::setId, CommitmentItem::setOffer);
        return Mono.just(entities);
    }
}
