package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class CardProductDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(CardProductDTO.class);
        CardProductDTO cardProductDTO1 = new CardProductDTO();
        cardProductDTO1.setId(1L);
        CardProductDTO cardProductDTO2 = new CardProductDTO();
        assertThat(cardProductDTO1).isNotEqualTo(cardProductDTO2);
        cardProductDTO2.setId(cardProductDTO1.getId());
        assertThat(cardProductDTO1).isEqualTo(cardProductDTO2);
        cardProductDTO2.setId(2L);
        assertThat(cardProductDTO1).isNotEqualTo(cardProductDTO2);
        cardProductDTO1.setId(null);
        assertThat(cardProductDTO1).isNotEqualTo(cardProductDTO2);
    }
}
