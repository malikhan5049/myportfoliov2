package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.BudgetEnvelope;
import com.okta.developer.mfg.service.dto.BudgetEnvelopeDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link BudgetEnvelope} and its DTO {@link BudgetEnvelopeDTO}.
 */
@Mapper(componentModel = "spring")
public interface BudgetEnvelopeMapper extends EntityMapper<BudgetEnvelopeDTO, BudgetEnvelope> {}
