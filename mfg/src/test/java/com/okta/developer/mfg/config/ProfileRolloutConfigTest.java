package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;

/**
 * Guards the rollout profile configuration: the base profile keeps every feature toggle off and the Overpass defaults
 * disabled, while dev and prod enable the taxonomy, matching and insights flags and expose the Overpass kill switch
 * with the profile-specific default (dev on, prod off until ODbL acceptance). Reads the main configuration files from
 * the module source tree because the test classpath ships its own {@code config/application.yml}.
 */
class ProfileRolloutConfigTest {

    private static final String TAXONOMY_ENABLED = "mfg.features.taxonomy.enabled";
    private static final String MATCHING_ENABLED = "mfg.features.nearby-business-matching.enabled";
    private static final String INSIGHTS_ENABLED = "mfg.features.insights.enabled";
    private static final String OVERPASS_ENABLED = "mfg.nearby.overpass.enabled";

    @Test
    void base_application_keeps_all_feature_flags_false_and_overpass_disabled_with_spec_defaults() throws Exception {
        Map<String, String> base = load("application.yml");

        assertThat(base.get(TAXONOMY_ENABLED)).isEqualTo("false");
        assertThat(base.get(MATCHING_ENABLED)).isEqualTo("false");
        assertThat(base.get(INSIGHTS_ENABLED)).isEqualTo("false");
        assertThat(base.get(OVERPASS_ENABLED)).isEqualTo("false");

        assertThat(base.get("mfg.nearby.overpass.url")).isEqualTo("https://overpass-api.de/api/interpreter");
        assertThat(base.get("mfg.nearby.overpass.cache-ttl-hours")).isEqualTo("24");
        assertThat(base.get("mfg.nearby.overpass.stale-retention-days")).isEqualTo("7");
        assertThat(base.get("mfg.nearby.overpass.timeout-millis")).isEqualTo("4000");
        assertThat(base.get("mfg.nearby.overpass.min-request-interval-millis")).isEqualTo("2000");
        assertThat(base.get("mfg.nearby.overpass.max-requests-per-hour")).isEqualTo("120");
        assertThat(base.get("mfg.nearby.city-fallback-radius-metres")).isEqualTo("15000");
    }

    @Test
    void dev_and_prod_enable_taxonomy_matching_and_insights_and_wire_overpass_kill_switch() throws Exception {
        Map<String, String> dev = load("application-dev.yml");
        Map<String, String> prod = load("application-prod.yml");

        for (Map<String, String> profile : List.of(dev, prod)) {
            assertThat(profile.get(TAXONOMY_ENABLED)).isEqualTo("true");
            assertThat(profile.get(MATCHING_ENABLED)).isEqualTo("true");
            assertThat(profile.get(INSIGHTS_ENABLED)).isEqualTo("true");
        }
        assertThat(dev.get(OVERPASS_ENABLED)).isEqualTo("${MFG_NEARBY_OVERPASS_ENABLED:true}");
        assertThat(prod.get(OVERPASS_ENABLED)).isEqualTo("${MFG_NEARBY_OVERPASS_ENABLED:false}");

        // The existing live-source kill switches stay untouched in both rollout profiles.
        assertThat(dev.get("mfg.sources.couponsradar.enabled")).isEqualTo("${MFG_SOURCES_COUPONSRADAR_ENABLED:true}");
        assertThat(prod.get("mfg.sources.couponsradar.enabled")).isEqualTo("${MFG_SOURCES_COUPONSRADAR_ENABLED:true}");
    }

    private static Map<String, String> load(String fileName) throws Exception {
        Path path = Path.of("src/main/resources/config", fileName);
        if (!Files.exists(path)) {
            path = Path.of("mfg/src/main/resources/config", fileName);
        }
        assertThat(path).as("configuration resource %s", fileName).exists();
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(fileName, new FileSystemResource(path));
        Map<String, String> values = new LinkedHashMap<>();
        for (PropertySource<?> source : sources) {
            if (source instanceof EnumerablePropertySource<?> enumerable) {
                for (String name : enumerable.getPropertyNames()) {
                    Object value = source.getProperty(name);
                    if (value != null) {
                        values.put(name, String.valueOf(value));
                    }
                }
            }
        }
        return values;
    }
}
