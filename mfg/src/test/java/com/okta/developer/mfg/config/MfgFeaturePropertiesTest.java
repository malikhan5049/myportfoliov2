package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class MfgFeaturePropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(
        FeatureConfig.class
    );

    @Test
    void null_toggles_default_to_disabled() {
        MfgFeatureProperties properties = new MfgFeatureProperties(null, null, null);

        assertThat(properties.taxonomy()).isEqualTo(new MfgFeatureProperties.Toggle(false));
        assertThat(properties.nearbyBusinessMatching()).isEqualTo(new MfgFeatureProperties.Toggle(false));
        assertThat(properties.insights()).isEqualTo(new MfgFeatureProperties.Toggle(false));
        assertThat(properties.taxonomyEnabled()).isFalse();
        assertThat(properties.nearbyBusinessMatchingEnabled()).isFalse();
        assertThat(properties.insightsEnabled()).isFalse();
    }

    @Test
    void explicit_toggles_are_exposed_through_named_accessors() {
        MfgFeatureProperties properties = new MfgFeatureProperties(
            new MfgFeatureProperties.Toggle(true),
            new MfgFeatureProperties.Toggle(false),
            new MfgFeatureProperties.Toggle(true)
        );

        assertThat(properties.taxonomyEnabled()).isTrue();
        assertThat(properties.nearbyBusinessMatchingEnabled()).isFalse();
        assertThat(properties.insightsEnabled()).isTrue();
    }

    @Test
    void binds_taxonomy_enabled_flag() {
        runner
            .withPropertyValues("mfg.features.taxonomy.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                MfgFeatureProperties properties = context.getBean(MfgFeatureProperties.class);
                assertThat(properties.taxonomyEnabled()).isTrue();
                assertThat(properties.nearbyBusinessMatchingEnabled()).isFalse();
                assertThat(properties.insightsEnabled()).isFalse();
            });
    }

    @Test
    void binds_all_feature_flags_independently() {
        runner
            .withPropertyValues(
                "mfg.features.taxonomy.enabled=false",
                "mfg.features.nearby-business-matching.enabled=true",
                "mfg.features.insights.enabled=true"
            )
            .run(context -> {
                assertThat(context).hasNotFailed();
                MfgFeatureProperties properties = context.getBean(MfgFeatureProperties.class);
                assertThat(properties.taxonomyEnabled()).isFalse();
                assertThat(properties.nearbyBusinessMatchingEnabled()).isTrue();
                assertThat(properties.insightsEnabled()).isTrue();
            });
    }

    @Test
    void missing_properties_bind_to_disabled_defaults() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            MfgFeatureProperties properties = context.getBean(MfgFeatureProperties.class);
            assertThat(properties.taxonomyEnabled()).isFalse();
            assertThat(properties.nearbyBusinessMatchingEnabled()).isFalse();
            assertThat(properties.insightsEnabled()).isFalse();
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MfgFeatureProperties.class)
    static class FeatureConfig {}
}
