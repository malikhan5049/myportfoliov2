package com.okta.developer.gateway.domain;

import static com.okta.developer.gateway.domain.AppCardTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.gateway.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class AppCardTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(AppCard.class);
        AppCard appCard1 = getAppCardSample1();
        AppCard appCard2 = new AppCard();
        assertThat(appCard1).isNotEqualTo(appCard2);

        appCard2.setId(appCard1.getId());
        assertThat(appCard1).isEqualTo(appCard2);

        appCard2 = getAppCardSample2();
        assertThat(appCard1).isNotEqualTo(appCard2);
    }
}
