package com.okta.developer.mfg.domain;

import static com.okta.developer.mfg.domain.SaleSeasonTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class SaleSeasonTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(SaleSeason.class);
        SaleSeason saleSeason1 = getSaleSeasonSample1();
        SaleSeason saleSeason2 = new SaleSeason();
        assertThat(saleSeason1).isNotEqualTo(saleSeason2);

        saleSeason2.setId(saleSeason1.getId());
        assertThat(saleSeason1).isEqualTo(saleSeason2);

        saleSeason2 = getSaleSeasonSample2();
        assertThat(saleSeason1).isNotEqualTo(saleSeason2);
    }
}
