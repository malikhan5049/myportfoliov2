package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class OfferSourcesPropertiesTest {

    @Test
    void empty_configuration_yields_empty_sources_map() {
        OfferSourcesProperties properties = bind(Map.of());

        assertThat(properties.getSources()).isEmpty();
    }

    @Test
    void binds_source_keys_with_defaults() {
        OfferSourcesProperties properties = bind(
            Map.of("mfg.sources.couponsradar.type", "json", "mfg.sources.ksavoucherbank.type", "bank-json")
        );

        assertThat(properties.getSources()).containsOnlyKeys("couponsradar", "ksavoucherbank");
        OfferSourcesProperties.SourceConfig coupons = properties.getSources().get("couponsradar");

        assertThat(coupons.getType()).isEqualTo("json");
        assertThat(coupons.isEnabled()).isFalse();
        assertThat(coupons.getUrl()).isNull();
        assertThat(coupons.getTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(coupons.getMaxBytes()).isEqualTo(5_242_880);
        assertThat(coupons.effectiveMaxBytes()).isEqualTo(5_242_880);
        assertThat(coupons.getMinInterval()).isEqualTo(Duration.ZERO);
        assertThat(coupons.getPriority()).isEqualTo(100);
        assertThat(coupons.getMarkets()).isEmpty();
        assertThat(coupons.getLicense()).isNull();
        assertThat(coupons.getAttributionUrl()).isNull();
    }

    @Test
    void binds_explicit_overrides() {
        OfferSourcesProperties properties = bind(
            Map.ofEntries(
                Map.entry("mfg.sources.oroodtoday.type", "rss"),
                Map.entry("mfg.sources.oroodtoday.enabled", "true"),
                Map.entry("mfg.sources.oroodtoday.url", "https://example.test/feed.xml"),
                Map.entry("mfg.sources.oroodtoday.timeout", "PT5S"),
                Map.entry("mfg.sources.oroodtoday.max-bytes", "2097152"),
                Map.entry("mfg.sources.oroodtoday.min-interval", "PT30M"),
                Map.entry("mfg.sources.oroodtoday.priority", "60"),
                Map.entry("mfg.sources.oroodtoday.markets[0]", "SA"),
                Map.entry("mfg.sources.oroodtoday.markets[1]", "AE"),
                Map.entry("mfg.sources.oroodtoday.license", "CC BY 4.0"),
                Map.entry("mfg.sources.oroodtoday.attribution-url", "https://example.test/attribution")
            )
        );

        OfferSourcesProperties.SourceConfig orood = properties.getSources().get("oroodtoday");
        assertThat(orood.getType()).isEqualTo("rss");
        assertThat(orood.isEnabled()).isTrue();
        assertThat(orood.getUrl()).isEqualTo("https://example.test/feed.xml");
        assertThat(orood.getTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(orood.getMaxBytes()).isEqualTo(2_097_152);
        assertThat(orood.effectiveMaxBytes()).isEqualTo(2_097_152);
        assertThat(orood.getMinInterval()).isEqualTo(Duration.ofMinutes(30));
        assertThat(orood.getPriority()).isEqualTo(60);
        assertThat(orood.getMarkets()).containsExactly("SA", "AE");
        assertThat(orood.getLicense()).isEqualTo("CC BY 4.0");
        assertThat(orood.getAttributionUrl()).isEqualTo("https://example.test/attribution");
    }

    @Test
    void effective_max_bytes_falls_back_to_default_and_rejects_non_positive() {
        OfferSourcesProperties.SourceConfig source = new OfferSourcesProperties.SourceConfig();
        source.setMaxBytes(null);
        assertThat(source.effectiveMaxBytes()).isEqualTo(OfferSourcesProperties.DEFAULT_MAX_BYTES);

        source.setMaxBytes(0);
        assertThatThrownBy(source::effectiveMaxBytes).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maxBytes");
    }

    private OfferSourcesProperties bind(Map<String, Object> properties) {
        return new Binder(new MapConfigurationPropertySource(properties)).bindOrCreate("mfg", OfferSourcesProperties.class);
    }
}
