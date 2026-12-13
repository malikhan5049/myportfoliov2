package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.Commitment;
import com.okta.developer.mfg.domain.CommitmentItem;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.service.dto.CommitmentDTO;
import com.okta.developer.mfg.service.dto.CommitmentItemDTO;
import com.okta.developer.mfg.service.dto.OfferDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link CommitmentItem} and its DTO {@link CommitmentItemDTO}.
 */
@Mapper(componentModel = "spring")
public interface CommitmentItemMapper extends EntityMapper<CommitmentItemDTO, CommitmentItem> {
    @Mapping(target = "commitment", source = "commitment", qualifiedByName = "commitmentId")
    @Mapping(target = "offer", source = "offer", qualifiedByName = "offerId")
    CommitmentItemDTO toDto(CommitmentItem s);

    @Named("commitmentId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    CommitmentDTO toDtoCommitmentId(Commitment commitment);

    @Named("offerId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    OfferDTO toDtoOfferId(Offer offer);
}
