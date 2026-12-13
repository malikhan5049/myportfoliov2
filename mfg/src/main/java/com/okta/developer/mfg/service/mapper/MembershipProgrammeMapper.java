package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.MembershipProgramme;
import com.okta.developer.mfg.service.dto.MembershipProgrammeDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link MembershipProgramme} and its DTO {@link MembershipProgrammeDTO}.
 */
@Mapper(componentModel = "spring")
public interface MembershipProgrammeMapper extends EntityMapper<MembershipProgrammeDTO, MembershipProgramme> {}
