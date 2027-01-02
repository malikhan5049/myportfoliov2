package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AffiliatePropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(
        AffiliateConfig.class
    );

    @Test
    void defaults_are_safe_and_disabled() {
        AffiliateProperties properties = new AffiliateProperties();

        assertThat(properties.isEnabled()).isFalse();
        assertThat(properties.enabled()).isFalse();
        assertThat(properties.getClickSalt()).isEmpty();
        assertThat(properties.getPrograms()).isEmpty();

        AffiliateProperties.ProgramConfig program = new AffiliateProperties.ProgramConfig();
        assertThat(program.isEnabled()).isTrue();
        assertThat(program.getMerchant()).isEmpty();
        assertThat(program.getProgram()).isEmpty();
        assertThat(program.getTag()).isEmpty();
        assertThat(program.getTagParam()).isEqualTo("tag");
        assertThat(program.getTrackedUrlTemplate()).isEmpty();
    }

    @Test
    void binds_absent_properties_to_defaults() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            AffiliateProperties properties = context.getBean(AffiliateProperties.class);
            assertThat(properties.isEnabled()).isFalse();
            assertThat(properties.getClickSalt()).isEmpty();
            assertThat(properties.getPrograms()).isEmpty();
        });
    }

    @Test
    void binds_affiliate_overrides() {
        runner
            .withPropertyValues(
                "mfg.affiliate.enabled=true",
                "mfg.affiliate.click-salt=test-salt",
                "mfg.affiliate.programs.amazon-sa.merchant=amazon-sa",
                "mfg.affiliate.programs.amazon-sa.program=amazon-associates",
                "mfg.affiliate.programs.amazon-sa.enabled=false",
                "mfg.affiliate.programs.amazon-sa.tag=example-tag-20",
                "mfg.affiliate.programs.amazon-sa.tag-param=tag",
                "mfg.affiliate.programs.amazon-sa.tracked-url-template=https://tracker.example.test/go?tag={tag}&u={url}"
            )
            .run(context -> {
                assertThat(context).hasNotFailed();
                AffiliateProperties properties = context.getBean(AffiliateProperties.class);
                assertThat(properties.isEnabled()).isTrue();
                assertThat(properties.getClickSalt()).isEqualTo("test-salt");
                AffiliateProperties.ProgramConfig program = properties.getPrograms().get("amazon-sa");
                assertThat(program).isNotNull();
                assertThat(program.getMerchant()).isEqualTo("amazon-sa");
                assertThat(program.getProgram()).isEqualTo("amazon-associates");
                assertThat(program.isEnabled()).isFalse();
                assertThat(program.getTag()).isEqualTo("example-tag-20");
                assertThat(program.getTagParam()).isEqualTo("tag");
                assertThat(program.getTrackedUrlTemplate()).isEqualTo("https://tracker.example.test/go?tag={tag}&u={url}");
            });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AffiliateProperties.class)
    static class AffiliateConfig {}
}
