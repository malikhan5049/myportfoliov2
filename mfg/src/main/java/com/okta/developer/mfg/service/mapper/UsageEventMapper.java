package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.UsageEvent;
import com.okta.developer.mfg.service.dto.UsageEventDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link UsageEvent} and its DTO {@link UsageEventDTO}.
 */
@Mapper(componentModel = "spring")
public interface UsageEventMapper extends EntityMapper<UsageEventDTO, UsageEvent> {}
