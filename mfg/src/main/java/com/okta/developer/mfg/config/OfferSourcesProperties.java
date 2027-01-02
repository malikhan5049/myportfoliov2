package com.okta.developer.mfg.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for external live offer sources, bound from {@code mfg.sources.<sourceId>.*}.
 * Every source stays disabled unless explicitly enabled, so tests and local runs never reach the network.
 */
@ConfigurationProperties(prefix = "mfg")
public class OfferSourcesProperties {

    public static final int DEFAULT_MAX_BYTES = 5 * 1024 * 1024;

    private boolean allowPrivateRedirectTargets = false;

    private Map<String, SourceConfig> sources = new LinkedHashMap<>();

    /**
     * When true, live feed redirects may target private/loopback/link-local hosts. Off by default so redirects
     * cannot be used as an SSRF vector; the local HTTP test servers use the explicit test constructor instead.
     */
    public boolean isAllowPrivateRedirectTargets() {
        return allowPrivateRedirectTargets;
    }

    public void setAllowPrivateRedirectTargets(boolean allowPrivateRedirectTargets) {
        this.allowPrivateRedirectTargets = allowPrivateRedirectTargets;
    }

    public Map<String, SourceConfig> getSources() {
        return sources;
    }

    public void setSources(Map<String, SourceConfig> sources) {
        this.sources = sources == null ? new LinkedHashMap<>() : new LinkedHashMap<>(sources);
    }

    public static class SourceConfig {

        public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);
        public static final Duration DEFAULT_MIN_INTERVAL = Duration.ZERO;
        public static final int DEFAULT_PRIORITY = 100;

        private String type;
        private boolean enabled = false;
        private String url;
        private Duration timeout = DEFAULT_TIMEOUT;
        private Integer maxBytes = DEFAULT_MAX_BYTES;
        private Duration minInterval = DEFAULT_MIN_INTERVAL;
        private int priority = DEFAULT_PRIORITY;
        private List<String> markets = new ArrayList<>();
        private String license;
        private String attributionUrl;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public Duration getTimeout() {
            return timeout;
        }

        public void setTimeout(Duration timeout) {
            this.timeout = timeout;
        }

        public Integer getMaxBytes() {
            return maxBytes;
        }

        public void setMaxBytes(Integer maxBytes) {
            this.maxBytes = maxBytes;
        }

        public int effectiveMaxBytes() {
            int limit = maxBytes == null ? DEFAULT_MAX_BYTES : maxBytes;
            if (limit < 1) {
                throw new IllegalArgumentException("maxBytes must be positive");
            }
            return limit;
        }

        public Duration getMinInterval() {
            return minInterval;
        }

        public void setMinInterval(Duration minInterval) {
            this.minInterval = minInterval;
        }

        public int getPriority() {
            return priority;
        }

        public void setPriority(int priority) {
            this.priority = priority;
        }

        public List<String> getMarkets() {
            return markets;
        }

        public void setMarkets(List<String> markets) {
            this.markets = markets == null ? new ArrayList<>() : new ArrayList<>(markets);
        }

        public String getLicense() {
            return license;
        }

        public void setLicense(String license) {
            this.license = license;
        }

        public String getAttributionUrl() {
            return attributionUrl;
        }

        public void setAttributionUrl(String attributionUrl) {
            this.attributionUrl = attributionUrl;
        }
    }
}
