package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.EligibilityRule;
import com.okta.developer.mfg.domain.MembershipProgramme;
import com.okta.developer.mfg.domain.Offer;
import java.util.List;
import java.util.Map;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.r2dbc.dialect.R2dbcDialect;
import reactor.core.publisher.Mono;

/**
 * Spring Data R2DBC custom repository implementation for the EligibilityRule entity.
 */
@SuppressWarnings("unused")
class EligibilityRuleRepositoryInternalImpl
    extends AbstractR2dbcRepository<EligibilityRule, Long>
    implements EligibilityRuleRepositoryInternal
{

    private static final String SELECT_WITH_RELATIONS_SQL = "SELECT e.* FROM eligibility_rule e";

    // The clients sort by the related entity display field, with the entity id as secondary sort.
    private static final Map<String, String> SORT_COLUMNS = Map.ofEntries(
        Map.entry("id", "e.id"),
        Map.entry("offer.id", "e.offer_id"),
        Map.entry("cardProduct.id", "e.card_product_id"),
        Map.entry("programme.id", "e.programme_id")
    );

    public EligibilityRuleRepositoryInternalImpl(R2dbcEntityTemplate template, R2dbcConverter converter, R2dbcDialect dialect) {
        super(EligibilityRule.class, template, converter, dialect);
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
    protected Mono<List<EligibilityRule>> populateRelationships(List<EligibilityRule> entities) {
        reference(entities, EligibilityRule::getOfferId, Offer::new, Offer::setId, EligibilityRule::setOffer);
        reference(entities, EligibilityRule::getCardProductId, CardProduct::new, CardProduct::setId, EligibilityRule::setCardProduct);
        reference(
            entities,
            EligibilityRule::getProgrammeId,
            MembershipProgramme::new,
            MembershipProgramme::setId,
            EligibilityRule::setProgramme
        );
        return Mono.just(entities);
    }
}
