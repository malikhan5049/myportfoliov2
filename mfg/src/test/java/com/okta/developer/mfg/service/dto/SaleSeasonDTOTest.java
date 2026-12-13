package com.okta.developer.mfg.service.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class SaleSeasonDTOTest {

    @Test
    void dtoEqualsVerifier() throws Exception {
        TestUtil.equalsVerifier(SaleSeasonDTO.class);
        SaleSeasonDTO saleSeasonDTO1 = new SaleSeasonDTO();
        saleSeasonDTO1.setId(1L);
        SaleSeasonDTO saleSeasonDTO2 = new SaleSeasonDTO();
        assertThat(saleSeasonDTO1).isNotEqualTo(saleSeasonDTO2);
        saleSeasonDTO2.setId(saleSeasonDTO1.getId());
        assertThat(saleSeasonDTO1).isEqualTo(saleSeasonDTO2);
        saleSeasonDTO2.setId(2L);
        assertThat(saleSeasonDTO1).isNotEqualTo(saleSeasonDTO2);
        saleSeasonDTO1.setId(null);
        assertThat(saleSeasonDTO1).isNotEqualTo(saleSeasonDTO2);
    }
}
