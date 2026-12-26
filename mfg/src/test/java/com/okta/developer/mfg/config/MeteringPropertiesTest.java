package com.okta.developer.mfg.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.okta.developer.mfg.config.MeteringProperties.FeatureQuota;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MeteringPropertiesTest {

    @Test
    void valid_features_are_kept_and_quota_looks_up_by_name() {
        Map<String, FeatureQuota> source = new HashMap<>();
        source.put("map_session", new FeatureQuota(120L, 1));
        MeteringProperties properties = new MeteringProperties(source);

        assertThat(properties.features()).containsEntry("map_session", new FeatureQuota(120L, 1));
        assertThat(properties.quota("map_session")).isEqualTo(Optional.of(new FeatureQuota(120L, 1)));
        assertThat(properties.quota("place_search")).isEmpty();
        assertThat(properties.quota(null)).isEmpty();
        assertThat(properties.quota("  ")).isEmpty();
    }

    @Test
    void constructor_copies_the_map_defensively() {
        Map<String, FeatureQuota> source = new HashMap<>();
        source.put("map_session", new FeatureQuota(120L, 1));
        MeteringProperties properties = new MeteringProperties(source);

        source.clear();

        assertThat(properties.features()).containsEntry("map_session", new FeatureQuota(120L, 1));
        assertThatThrownBy(() -> properties.features().put("place_search", new FeatureQuota(1L, 1))).isInstanceOf(
            UnsupportedOperationException.class
        );
    }

    @Test
    void null_map_is_rejected() {
        assertThatThrownBy(() -> new MeteringProperties(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("features");
    }

    @Test
    void blank_or_null_feature_names_are_rejected() {
        Map<String, FeatureQuota> blank = new HashMap<>();
        blank.put("  ", new FeatureQuota(1L, 1));
        assertThatThrownBy(() -> new MeteringProperties(blank))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("blank");

        Map<String, FeatureQuota> nullKey = new HashMap<>();
        nullKey.put(null, new FeatureQuota(1L, 1));
        assertThatThrownBy(() -> new MeteringProperties(nullKey))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("blank");
    }

    @Test
    void null_feature_quota_is_rejected() {
        Map<String, FeatureQuota> source = new HashMap<>();
        source.put("map_session", null);
        assertThatThrownBy(() -> new MeteringProperties(source))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("map_session");
    }

    @Test
    void negative_limit_is_rejected_but_zero_is_allowed() {
        Map<String, FeatureQuota> negative = new HashMap<>();
        negative.put("map_session", new FeatureQuota(-1L, 1));
        assertThatThrownBy(() -> new MeteringProperties(negative))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("limit");

        MeteringProperties zero = new MeteringProperties(Map.of("map_session", new FeatureQuota(0L, 1)));
        assertThat(zero.quota("map_session")).contains(new FeatureQuota(0L, 1));
    }

    @Test
    void cost_units_must_be_at_least_one() {
        assertThatThrownBy(() -> new MeteringProperties(Map.of("map_session", new FeatureQuota(10L, 0))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("cost-units");
        assertThatThrownBy(() -> new MeteringProperties(Map.of("map_session", new FeatureQuota(10L, -1))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("cost-units");
    }
}
