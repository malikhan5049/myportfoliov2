package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.service.dto.MerchantDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link Merchant} and its DTO {@link MerchantDTO}.
 */
@Mapper(componentModel = "spring")
public interface MerchantMapper extends EntityMapper<MerchantDTO, Merchant> {}
