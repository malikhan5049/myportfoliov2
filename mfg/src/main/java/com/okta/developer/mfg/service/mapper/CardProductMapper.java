package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.service.dto.CardProductDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link CardProduct} and its DTO {@link CardProductDTO}.
 */
@Mapper(componentModel = "spring")
public interface CardProductMapper extends EntityMapper<CardProductDTO, CardProduct> {}
