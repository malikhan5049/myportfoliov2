package com.okta.developer.mfg.service.importer.live;

import com.okta.developer.mfg.config.OfferSourcesProperties.SourceConfig;
import com.okta.developer.mfg.service.importer.SourceAdapter;
import java.time.Clock;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Provides {@link KsaVoucherCodesAdapter} instances for configured sources of type {@code ksavouchercodes}.
 */
@Component
public class KsaVoucherCodesSourceProvider implements SourceAdapterProvider {

    public static final String TYPE = "ksavouchercodes";

    private final FeedHttpClient http;
    private final ObjectMapper mapper;
    private final Clock clock;

    public KsaVoucherCodesSourceProvider(FeedHttpClient http, ObjectMapper mapper, Clock clock) {
        this.http = http;
        this.mapper = mapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public SourceAdapter create(SourceConfig config) {
        return new KsaVoucherCodesAdapter(config, http, mapper, clock);
    }
}
