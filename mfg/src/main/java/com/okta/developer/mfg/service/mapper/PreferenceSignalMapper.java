package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.domain.PreferenceSignal;
import com.okta.developer.mfg.service.dto.MerchantDTO;
import com.okta.developer.mfg.service.dto.PreferenceSignalDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link PreferenceSignal} and its DTO {@link PreferenceSignalDTO}.
 */
@Mapper(componentModel = "spring")
public interface PreferenceSignalMapper extends EntityMapper<PreferenceSignalDTO, PreferenceSignal> {
    @Mapping(target = "merchant", source = "merchant", qualifiedByName = "merchantId")
    PreferenceSignalDTO toDto(PreferenceSignal s);

    @Named("merchantId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    MerchantDTO toDtoMerchantId(Merchant merchant);
}
