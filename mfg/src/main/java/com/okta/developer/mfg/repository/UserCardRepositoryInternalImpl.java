package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.UserCard;
import java.util.List;
import java.util.Map;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.r2dbc.dialect.R2dbcDialect;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC custom repository implementation for the UserCard entity.
 */
@SuppressWarnings("unused")
class UserCardRepositoryInternalImpl extends AbstractR2dbcRepository<UserCard, Long> implements UserCardRepositoryInternal {

    private static final String SELECT_WITH_RELATIONS_SQL = "SELECT e.* FROM user_card e";

    // The clients sort by the related entity display field, with the entity id as secondary sort.
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
        Map.entry("id", "e.id"),
        Map.entry("cardProduct.id", "e.card_product_id")
    );

    public UserCardRepositoryInternalImpl(R2dbcEntityTemplate template, R2dbcConverter converter, R2dbcDialect dialect) {
        super(UserCard.class, template, converter, dialect);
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
    protected Mono<List<UserCard>> populateRelationships(List<UserCard> entities) {
        reference(entities, UserCard::getCardProductId, CardProduct::new, CardProduct::setId, UserCard::setCardProduct);
        return Mono.just(entities);
    }
}
