package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class NearbyPropertiesTest {

    private static final String DEFAULT_URL = "https://overpass-api.de/api/interpreter";

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(
        NearbyConfig.class
    );

    @Test
    void null_overpass_defaults_to_safe_disabled_configuration() {
        NearbyProperties properties = new NearbyProperties(15000, null);

        assertThat(properties.cityFallbackRadiusMetres()).isEqualTo(15000);
        NearbyProperties.OverpassProperties overpass = properties.overpass();
        assertThat(overpass).isNotNull();
        assertThat(overpass.enabled()).isFalse();
        assertThat(overpass.url()).isEqualTo(DEFAULT_URL);
        assertThat(overpass.cacheTtlHours()).isEqualTo(24);
        assertThat(overpass.staleRetentionDays()).isEqualTo(7);
        assertThat(overpass.timeoutMillis()).isEqualTo(4000);
        assertThat(overpass.maxConcurrentRequests()).isEqualTo(1);
        assertThat(overpass.minRequestIntervalMillis()).isEqualTo(2000L);
        assertThat(overpass.maxRequestsPerHour()).isEqualTo(120);
    }

    @Test
    void city_fallback_radius_must_be_positive() {
        assertThatThrownBy(() -> new NearbyProperties(0, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.city-fallback-radius-metres");
        assertThatThrownBy(() -> new NearbyProperties(-1, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.city-fallback-radius-metres");
    }

    @Test
    void invalid_overpass_limits_are_rejected_with_property_names() {
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, DEFAULT_URL, 0, 7, 4000, 1, 2000L, 120)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.cache-ttl-hours");
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, DEFAULT_URL, 24, 0, 4000, 1, 2000L, 120)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.stale-retention-days");
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, DEFAULT_URL, 24, 7, 0, 1, 2000L, 120)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.timeout-millis");
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, DEFAULT_URL, 24, 7, 4000, 0, 2000L, 120)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.max-concurrent-requests");
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, DEFAULT_URL, 24, 7, 4000, 1, -1L, 120)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.min-request-interval-millis");
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, DEFAULT_URL, 24, 7, 4000, 1, 2000L, 0)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.max-requests-per-hour");
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, " ", 24, 7, 4000, 1, 2000L, 120)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.url");
        assertThatThrownBy(() ->
            new NearbyProperties.OverpassProperties(false, "ftp://example.test/overpass", 24, 7, 4000, 1, 2000L, 120)
        )
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("mfg.nearby.overpass.url");
    }

    @Test
    void binds_defaults_when_properties_are_absent() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            NearbyProperties properties = context.getBean(NearbyProperties.class);
            assertThat(properties.cityFallbackRadiusMetres()).isEqualTo(15000);
            assertThat(properties.overpass().enabled()).isFalse();
            assertThat(properties.overpass().url()).isEqualTo(DEFAULT_URL);
            assertThat(properties.overpass().cacheTtlHours()).isEqualTo(24);
            assertThat(properties.overpass().staleRetentionDays()).isEqualTo(7);
            assertThat(properties.overpass().timeoutMillis()).isEqualTo(4000);
            assertThat(properties.overpass().maxConcurrentRequests()).isEqualTo(1);
            assertThat(properties.overpass().minRequestIntervalMillis()).isEqualTo(2000L);
            assertThat(properties.overpass().maxRequestsPerHour()).isEqualTo(120);
        });
    }

    @Test
    void binds_explicit_nearby_overrides() {
        runner
            .withPropertyValues(
                "mfg.nearby.city-fallback-radius-metres=20000",
                "mfg.nearby.overpass.enabled=true",
                "mfg.nearby.overpass.url=https://overpass.example.test/api",
                "mfg.nearby.overpass.cache-ttl-hours=6",
                "mfg.nearby.overpass.stale-retention-days=3",
                "mfg.nearby.overpass.timeout-millis=2500",
                "mfg.nearby.overpass.max-concurrent-requests=2",
                "mfg.nearby.overpass.min-request-interval-millis=500",
                "mfg.nearby.overpass.max-requests-per-hour=60"
            )
            .run(context -> {
                assertThat(context).hasNotFailed();
                NearbyProperties properties = context.getBean(NearbyProperties.class);
                assertThat(properties.cityFallbackRadiusMetres()).isEqualTo(20000);
                NearbyProperties.OverpassProperties overpass = properties.overpass();
                assertThat(overpass.enabled()).isTrue();
                assertThat(overpass.url()).isEqualTo("https://overpass.example.test/api");
                assertThat(overpass.cacheTtlHours()).isEqualTo(6);
                assertThat(overpass.staleRetentionDays()).isEqualTo(3);
                assertThat(overpass.timeoutMillis()).isEqualTo(2500);
                assertThat(overpass.maxConcurrentRequests()).isEqualTo(2);
                assertThat(overpass.minRequestIntervalMillis()).isEqualTo(500L);
                assertThat(overpass.maxRequestsPerHour()).isEqualTo(60);
            });
    }

    @Test
    void partial_overpass_overrides_keep_component_defaults() {
        runner
            .withPropertyValues("mfg.nearby.overpass.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                NearbyProperties.OverpassProperties overpass = context
                    .getBean(NearbyProperties.class)
                    .overpass();
                assertThat(overpass.enabled()).isTrue();
                assertThat(overpass.url()).isEqualTo(DEFAULT_URL);
                assertThat(overpass.timeoutMillis()).isEqualTo(4000);
            });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(NearbyProperties.class)
    static class NearbyConfig {}
}
