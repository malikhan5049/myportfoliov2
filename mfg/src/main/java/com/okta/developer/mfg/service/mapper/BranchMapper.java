package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.Branch;
import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.service.dto.BranchDTO;
import com.okta.developer.mfg.service.dto.MerchantDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link Branch} and its DTO {@link BranchDTO}.
 */
@Mapper(componentModel = "spring")
public interface BranchMapper extends EntityMapper<BranchDTO, Branch> {
    @Mapping(target = "merchant", source = "merchant", qualifiedByName = "merchantId")
    BranchDTO toDto(Branch s);

    @Named("merchantId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    MerchantDTO toDtoMerchantId(Merchant merchant);
}
