package com.okta.developer.mfg.service.importer.live;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.config.OfferSourcesProperties;
import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

class SourceAdapterFactoryTest {

    private static SourceConfig config(String type, boolean enabled) {
        SourceConfig config = new SourceConfig();
        config.setType(type);
        config.setEnabled(enabled);
        return config;
    }

    private static SourceAdapter adapter() {
        return Flux::empty;
    }

    @Test
    void disabled_sources_are_skipped_without_invoking_the_provider() {
        List<SourceConfig> created = new ArrayList<>();
        SourceAdapterProvider provider = new StubProvider("feed", created);
        OfferSourcesProperties properties = new OfferSourcesProperties();
        properties.setSources(Map.of("first", config("feed", false)));

        SourceAdapterFactory factory = new SourceAdapterFactory(properties, List.of(provider));

        assertThat(factory.enabledAdapters()).isEmpty();
        assertThat(created).isEmpty();
    }

    @Test
    void enabled_sources_with_an_unknown_type_are_skipped() {
        List<SourceConfig> created = new ArrayList<>();
        SourceAdapterProvider provider = new StubProvider("feed", created);
        OfferSourcesProperties properties = new OfferSourcesProperties();
        properties.setSources(Map.of("first", config("mystery", true)));

        SourceAdapterFactory factory = new SourceAdapterFactory(properties, List.of(provider));

        assertThat(factory.enabledAdapters()).isEmpty();
        assertThat(created).isEmpty();
    }

    @Test
    void provider_is_invoked_and_enabled_adapters_are_returned_in_config_order() {
        List<SourceConfig> created = new ArrayList<>();
        SourceAdapterProvider feedProvider = new StubProvider("feed", created);
        List<SourceConfig> rssCreated = new ArrayList<>();
        SourceAdapterProvider rssProvider = new StubProvider("rss", rssCreated);
        SourceConfig first = config("feed", true);
        SourceConfig disabled = config("feed", false);
        SourceConfig second = config("rss", true);
        Map<String, SourceConfig> sources = new LinkedHashMap<>();
        sources.put("first", first);
        sources.put("disabled", disabled);
        sources.put("second", second);
        OfferSourcesProperties properties = new OfferSourcesProperties();
        properties.setSources(sources);

        SourceAdapterFactory factory = new SourceAdapterFactory(properties, List.of(feedProvider, rssProvider));

        List<SourceAdapter> adapters = factory.enabledAdapters();

        assertThat(adapters).hasSize(2);
        assertThat(created).containsExactly(first);
        assertThat(rssCreated).containsExactly(second);
    }

    @Test
    void a_source_without_a_type_uses_its_config_key_as_the_type() {
        List<SourceConfig> created = new ArrayList<>();
        SourceAdapterProvider provider = new StubProvider("keyed", created);
        SourceConfig source = config(null, true);
        OfferSourcesProperties properties = new OfferSourcesProperties();
        Map<String, SourceConfig> sources = new LinkedHashMap<>();
        sources.put("keyed", source);
        properties.setSources(sources);

        SourceAdapterFactory factory = new SourceAdapterFactory(properties, List.of(provider));

        assertThat(factory.enabledAdapters()).hasSize(1);
        assertThat(created).containsExactly(source);
    }

    @Test
    void a_provider_failure_is_logged_and_skipped_without_blocking_other_sources() {
        List<SourceConfig> created = new ArrayList<>();
        SourceAdapterProvider broken = new SourceAdapterProvider() {
            @Override
            public String type() {
                return "broken";
            }

            @Override
            public SourceAdapter create(SourceConfig config) {
                throw new IllegalStateException("cannot build");
            }
        };
        SourceAdapterProvider feedProvider = new StubProvider("feed", created);
        Map<String, SourceConfig> sources = new LinkedHashMap<>();
        sources.put("first", config("broken", true));
        sources.put("second", config("feed", true));
        OfferSourcesProperties properties = new OfferSourcesProperties();
        properties.setSources(sources);

        SourceAdapterFactory factory = new SourceAdapterFactory(properties, List.of(broken, feedProvider));

        assertThat(factory.enabledAdapters()).hasSize(1);
        assertThat(created).hasSize(1);
    }

    private static final class StubProvider implements SourceAdapterProvider {

        private final String type;
        private final List<SourceConfig> created;

        private StubProvider(String type, List<SourceConfig> created) {
            this.type = type;
            this.created = created;
        }

        @Override
        public String type() {
            return type;
        }

        @Override
        public SourceAdapter create(SourceConfig config) {
            created.add(config);
            return adapter();
        }
    }
}
