package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Branch;
import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.domain.Offer;
import java.util.List;
import java.util.Map;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.r2dbc.dialect.R2dbcDialect;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC custom repository implementation for the Offer entity.
 */
@SuppressWarnings("unused")
class OfferRepositoryInternalImpl extends AbstractR2dbcRepository<Offer, Long> implements OfferRepositoryInternal {

    private static final String SELECT_WITH_RELATIONS_SQL = "SELECT e.* FROM offer e";

    // The clients sort by the related entity display field, with the entity id as secondary sort.
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
        Map.entry("id", "e.id"),
        Map.entry("merchant.id", "e.merchant_id"),
        Map.entry("branch.id", "e.branch_id")
    );

    public OfferRepositoryInternalImpl(R2dbcEntityTemplate template, R2dbcConverter converter, R2dbcDialect dialect) {
        super(Offer.class, template, converter, dialect);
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
    protected Mono<List<Offer>> populateRelationships(List<Offer> entities) {
        reference(entities, Offer::getMerchantId, Merchant::new, Merchant::setId, Offer::setMerchant);
        reference(entities, Offer::getBranchId, Branch::new, Branch::setId, Offer::setBranch);
        return Mono.just(entities);
    }
}
