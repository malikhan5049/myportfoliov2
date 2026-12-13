package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.service.dto.SaleSeasonDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link SaleSeason} and its DTO {@link SaleSeasonDTO}.
 */
@Mapper(componentModel = "spring")
public interface SaleSeasonMapper extends EntityMapper<SaleSeasonDTO, SaleSeason> {}
