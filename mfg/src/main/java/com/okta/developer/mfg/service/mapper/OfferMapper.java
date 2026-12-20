package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.Branch;
import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.service.dto.BranchDTO;
import com.okta.developer.mfg.service.dto.MerchantDTO;
import com.okta.developer.mfg.service.dto.OfferDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link Offer} and its DTO {@link OfferDTO}.
 */
@Mapper(componentModel = "spring")
public interface OfferMapper extends EntityMapper<OfferDTO, Offer> {
    @Override
    @Mapping(target = "datasetTier", defaultValue = "BACKGROUND")
    Offer toEntity(OfferDTO dto);

    @Mapping(target = "merchant", source = "merchant", qualifiedByName = "merchantId")
    @Mapping(target = "branch", source = "branch", qualifiedByName = "branchId")
    OfferDTO toDto(Offer s);

    @Named("merchantId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    MerchantDTO toDtoMerchantId(Merchant merchant);

    @Named("branchId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    BranchDTO toDtoBranchId(Branch branch);
}
