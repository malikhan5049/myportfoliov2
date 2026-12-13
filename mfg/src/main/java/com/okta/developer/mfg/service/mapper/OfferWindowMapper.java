package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.Offer;
import com.okta.developer.mfg.domain.OfferWindow;
import com.okta.developer.mfg.service.dto.OfferDTO;
import com.okta.developer.mfg.service.dto.OfferWindowDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link OfferWindow} and its DTO {@link OfferWindowDTO}.
 */
@Mapper(componentModel = "spring")
public interface OfferWindowMapper extends EntityMapper<OfferWindowDTO, OfferWindow> {
    @Mapping(target = "offer", source = "offer", qualifiedByName = "offerId")
    OfferWindowDTO toDto(OfferWindow s);

    @Named("offerId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    OfferDTO toDtoOfferId(Offer offer);
}
