package com.okta.developer.gateway.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.gateway.IntegrationTest;
import com.okta.developer.gateway.domain.AppCard;
import com.okta.developer.gateway.repository.AppCardRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Guards the landing page "Open service" contract: the seeded cards must open through the gateway
 * routes, not the standalone dev-server origins (:9001-:9004). Only the gateway is published by
 * docker compose, so absolute dev origins are unreachable there.
 */
@IntegrationTest
class AppCardTargetUrlChangelogIT {

    @Autowired
    private AppCardRepository appCardRepository;

    private String targetUrl(String serviceKey) {
        AppCard card = appCardRepository.findAll().filter(item -> serviceKey.equals(item.getServiceKey())).blockFirst();
        assertThat(card).as("seeded card for %s", serviceKey).isNotNull();
        return card.getTargetUrl();
    }

    @Test
    void seededCardsOpenThroughGatewayRoutes() {
        assertThat(targetUrl("blog")).isEqualTo("/blog");
        assertThat(targetUrl("store")).isEqualTo("/store");
        assertThat(targetUrl("orders")).isEqualTo("/orders");
        assertThat(targetUrl("payments")).isEqualTo("/payments");
        assertThat(targetUrl("mfg")).isEqualTo("/mfg");
    }
}
