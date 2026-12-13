package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.domain.PreferenceSignal;
import java.util.List;
import java.util.Map;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.r2dbc.dialect.R2dbcDialect;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC custom repository implementation for the PreferenceSignal entity.
 */
@SuppressWarnings("unused")
class PreferenceSignalRepositoryInternalImpl
    extends AbstractR2dbcRepository<PreferenceSignal, Long>
    implements PreferenceSignalRepositoryInternal
{

    private static final String SELECT_WITH_RELATIONS_SQL = "SELECT e.* FROM preference_signal e";

    // The clients sort by the related entity display field, with the entity id as secondary sort.
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
        Map.entry("id", "e.id"),
        Map.entry("merchant.id", "e.merchant_id")
    );

    public PreferenceSignalRepositoryInternalImpl(R2dbcEntityTemplate template, R2dbcConverter converter, R2dbcDialect dialect) {
        super(PreferenceSignal.class, template, converter, dialect);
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
    protected Mono<List<PreferenceSignal>> populateRelationships(List<PreferenceSignal> entities) {
        reference(entities, PreferenceSignal::getMerchantId, Merchant::new, Merchant::setId, PreferenceSignal::setMerchant);
        return Mono.just(entities);
    }
}
