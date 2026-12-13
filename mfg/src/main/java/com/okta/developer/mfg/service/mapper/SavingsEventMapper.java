package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.CommitmentItem;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.SavingsEvent;
import com.okta.developer.mfg.service.dto.CommitmentItemDTO;
import com.okta.developer.mfg.service.dto.OfferDTO;
import com.okta.developer.mfg.service.dto.SavingsEventDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link SavingsEvent} and its DTO {@link SavingsEventDTO}.
 */
@Mapper(componentModel = "spring")
public interface SavingsEventMapper extends EntityMapper<SavingsEventDTO, SavingsEvent> {
    @Mapping(target = "commitmentItem", source = "commitmentItem", qualifiedByName = "commitmentItemId")
    @Mapping(target = "offer", source = "offer", qualifiedByName = "offerId")
    SavingsEventDTO toDto(SavingsEvent s);

    @Named("commitmentItemId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    CommitmentItemDTO toDtoCommitmentItemId(CommitmentItem commitmentItem);

    @Named("offerId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    OfferDTO toDtoOfferId(Offer offer);
}
