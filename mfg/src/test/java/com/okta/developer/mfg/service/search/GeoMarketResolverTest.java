package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GeoMarketResolverTest {

    private final GeoMarketResolver resolver = new GeoMarketResolver();

    @Test
    void resolvesRiyadhToSaudiArabia() {
        assertThat(resolver.resolveCountry(24.7136, 46.6753)).contains("SA");
    }

    @Test
    void resolvesDubaiToUnitedArabEmirates() {
        assertThat(resolver.resolveCountry(25.2048, 55.2708)).contains("AE");
    }

    @Test
    void resolvesDohaToQatar() {
        assertThat(resolver.resolveCountry(25.2854, 51.5310)).contains("QA");
    }

    @Test
    void resolvesKuwaitCityToKuwait() {
        assertThat(resolver.resolveCountry(29.3759, 47.9774)).contains("KW");
    }

    @Test
    void resolvesManamaToBahrain() {
        assertThat(resolver.resolveCountry(26.2285, 50.5860)).contains("BH");
    }

    @Test
    void resolvesMuscatToOman() {
        assertThat(resolver.resolveCountry(23.5880, 58.3829)).contains("OM");
    }

    @Test
    void resolvesLondonOutsideEveryGccBoxToEmpty() {
        assertThat(resolver.resolveCountry(51.5074, -0.1278)).isEmpty();
    }

    @Test
    void resolvesKhobarOnTheSaudiSideOfTheQatarBoxToSaudiArabia() {
        assertThat(resolver.resolveCountry(26.2172, 50.1971)).contains("SA");
    }

    @Test
    void resolvesUnlistedPointToEmpty() {
        assertThat(resolver.resolveCountry(0.0, 0.0)).isEmpty();
    }
}
