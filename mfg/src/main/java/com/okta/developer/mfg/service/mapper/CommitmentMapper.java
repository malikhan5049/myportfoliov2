package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.Commitment;
import com.okta.developer.mfg.service.dto.CommitmentDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link Commitment} and its DTO {@link CommitmentDTO}.
 */
@Mapper(componentModel = "spring")
public interface CommitmentMapper extends EntityMapper<CommitmentDTO, Commitment> {}
