package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.service.search.OfferMarketPolicy.MarketResolution;
import java.util.List;
import org.junit.jupiter.api.Test;

class OfferMarketPolicyTest {

    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final double DUBAI_LAT = 25.2048;
    private static final double DUBAI_LON = 55.2708;
    private static final double LONDON_LAT = 51.5074;
    private static final double LONDON_LON = -0.1278;

    private final OfferMarketPolicy policy = new OfferMarketPolicy(new GeoMarketResolver());

    @Test
    void global_and_null_scope_visible_in_every_market_and_unresolved_country() {
        MarketResolution unresolved = new MarketResolution(false, null);
        MarketResolution riyadh = new MarketResolution(true, "SA");

        assertThat(policy.visible("GLOBAL", null, unresolved)).isTrue();
        assertThat(policy.visible("GLOBAL", null, riyadh)).isTrue();
        assertThat(policy.visible("GLOBAL", "US", new MarketResolution(true, "US"))).isTrue();
        assertThat(policy.visible(null, null, unresolved)).isTrue();
        assertThat(policy.visible(null, "SA", riyadh)).isTrue();
    }

    @Test
    void gcc_visible_only_for_gcc_resolved_countries() {
        for (String country : List.of("SA", "AE", "KW", "QA", "BH", "OM")) {
            assertThat(policy.visible("GCC", null, new MarketResolution(true, country)))
                .as("GCC in %s", country)
                .isTrue();
        }
        for (String country : List.of("US", "GB", "EG", "JO")) {
            assertThat(policy.visible("GCC", null, new MarketResolution(true, country)))
                .as("GCC in %s", country)
                .isFalse();
        }
        assertThat(policy.visible("GCC", "SA", new MarketResolution(false, null))).isFalse();
        assertThat(policy.visible("GCC", null, new MarketResolution(true, ""))).isFalse();
    }

    @Test
    void country_scope_requires_matching_resolved_country() {
        MarketResolution sa = new MarketResolution(true, "SA");
        MarketResolution ae = new MarketResolution(true, "AE");
        MarketResolution unresolved = new MarketResolution(false, null);

        assertThat(policy.visible("COUNTRY", "SA", sa)).isTrue();
        assertThat(policy.visible("COUNTRY", "SA", ae)).isFalse();
        assertThat(policy.visible("COUNTRY", "AE", sa)).isFalse();
        assertThat(policy.visible("COUNTRY", "SA", unresolved)).isFalse();
        assertThat(policy.visible("COUNTRY", null, sa)).isFalse();

        MarketResolution fromPoint = policy.resolve(RIYADH_LAT, RIYADH_LON, null);
        assertThat(fromPoint).isEqualTo(new MarketResolution(true, "SA"));
        assertThat(policy.visible("COUNTRY", "SA", fromPoint)).isTrue();

        MarketResolution overridden = policy.resolve(RIYADH_LAT, RIYADH_LON, "AE");
        assertThat(overridden).isEqualTo(new MarketResolution(true, "AE"));
        assertThat(policy.visible("COUNTRY", "AE", overridden)).isTrue();
        assertThat(policy.visible("COUNTRY", "SA", overridden)).isFalse();
    }

    @Test
    void invalid_country_code_override_is_rejected() {
        assertThatThrownBy(() -> policy.resolve(24.7, 46.7, "SAU"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("countryCode must be a 2-letter ISO code");
        assertThatThrownBy(() -> policy.resolve(24.7, 46.7, "S"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("countryCode must be a 2-letter ISO code");
        assertThatThrownBy(() -> policy.resolve(24.7, 46.7, "S1"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("countryCode must be a 2-letter ISO code");
        assertThatThrownBy(() -> policy.resolve(24.7, 46.7, " S "))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("countryCode must be a 2-letter ISO code");
    }

    @Test
    void resolve_uses_geo_boxes_and_optional_override() {
        assertThat(policy.resolve(RIYADH_LAT, RIYADH_LON, null)).isEqualTo(new MarketResolution(true, "SA"));
        assertThat(policy.resolve(DUBAI_LAT, DUBAI_LON, "")).isEqualTo(new MarketResolution(true, "AE"));
        assertThat(policy.resolve(LONDON_LAT, LONDON_LON, null)).isEqualTo(new MarketResolution(false, null));
        assertThat(policy.resolve(LONDON_LAT, LONDON_LON, "sa")).isEqualTo(new MarketResolution(true, "SA"));
    }

    @Test
    void unknown_market_scope_is_not_visible() {
        assertThat(policy.visible("UNKNOWN", null, new MarketResolution(true, "SA"))).isFalse();
        assertThat(policy.visible("COUNTRY", "SA", null)).isFalse();
    }
}
