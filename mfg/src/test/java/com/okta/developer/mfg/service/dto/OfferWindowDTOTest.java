package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class OfferWindowDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(OfferWindowDTO.class);
        OfferWindowDTO offerWindowDTO1 = new OfferWindowDTO();
        offerWindowDTO1.setId(1L);
        OfferWindowDTO offerWindowDTO2 = new OfferWindowDTO();
        assertThat(offerWindowDTO1).isNotEqualTo(offerWindowDTO2);
        offerWindowDTO2.setId(offerWindowDTO1.getId());
        assertThat(offerWindowDTO1).isEqualTo(offerWindowDTO2);
        offerWindowDTO2.setId(2L);
        assertThat(offerWindowDTO1).isNotEqualTo(offerWindowDTO2);
        offerWindowDTO1.setId(null);
        assertThat(offerWindowDTO1).isNotEqualTo(offerWindowDTO2);
    }
}
