package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.EligibilityRule;
import com.okta.developer.mfg.domain.MembershipProgramme;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.service.dto.CardProductDTO;
import com.okta.developer.mfg.service.dto.EligibilityRuleDTO;
import com.okta.developer.mfg.service.dto.MembershipProgrammeDTO;
import com.okta.developer.mfg.service.dto.OfferDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link EligibilityRule} and its DTO {@link EligibilityRuleDTO}.
 */
@Mapper(componentModel = "spring")
public interface EligibilityRuleMapper extends EntityMapper<EligibilityRuleDTO, EligibilityRule> {
    @Mapping(target = "offer", source = "offer", qualifiedByName = "offerId")
    @Mapping(target = "cardProduct", source = "cardProduct", qualifiedByName = "cardProductId")
    @Mapping(target = "programme", source = "programme", qualifiedByName = "membershipProgrammeId")
    EligibilityRuleDTO toDto(EligibilityRule s);

    @Named("offerId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    OfferDTO toDtoOfferId(Offer offer);

    @Named("cardProductId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    CardProductDTO toDtoCardProductId(CardProduct cardProduct);

    @Named("membershipProgrammeId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    MembershipProgrammeDTO toDtoMembershipProgrammeId(MembershipProgramme membershipProgramme);
}
