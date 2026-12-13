package com.okta.developer.mfg.service.mapper;

import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.UserCard;
import com.okta.developer.mfg.service.dto.CardProductDTO;
import com.okta.developer.mfg.service.dto.UserCardDTO;
import org.mapstruct.*;

/**
 * Mapper for the entity {@link UserCard} and its DTO {@link UserCardDTO}.
 */
@Mapper(componentModel = "spring")
public interface UserCardMapper extends EntityMapper<UserCardDTO, UserCard> {
    @Mapping(target = "cardProduct", source = "cardProduct", qualifiedByName = "cardProductId")
    UserCardDTO toDto(UserCard s);

    @Named("cardProductId")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    CardProductDTO toDtoCardProductId(CardProduct cardProduct);
}
