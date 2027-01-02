package com.okta.developer.mfg.config;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Server-side affiliate configuration: a global tracking toggle, the salt used to anonymise click session hashes
 * and per-programme tracking definitions. All tags, templates and secrets are supplied through environment variables;
 * the base profile keeps every programme disabled and tag-less.
 */
@ConfigurationProperties(prefix = "mfg.affiliate")
public class AffiliateProperties {

    private boolean enabled = false;

    private String clickSalt = "";

    private Map<String, ProgramConfig> programs = new LinkedHashMap<>();

    public AffiliateProperties() {}

    public AffiliateProperties(boolean enabled, String clickSalt, Map<String, ProgramConfig> programs) {
        this.enabled = enabled;
        this.clickSalt = clickSalt == null ? "" : clickSalt;
        this.programs = programs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(programs);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getClickSalt() {
        return clickSalt;
    }

    public String clickSalt() {
        return clickSalt;
    }

    public void setClickSalt(String clickSalt) {
        this.clickSalt = clickSalt == null ? "" : clickSalt;
    }

    public Map<String, ProgramConfig> getPrograms() {
        return programs;
    }

    public Map<String, ProgramConfig> programs() {
        return programs;
    }

    public void setPrograms(Map<String, ProgramConfig> programs) {
        this.programs = programs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(programs);
    }

    public static class ProgramConfig {

        private String merchant = "";

        private String program = "";

        private boolean enabled = true;

        private String tag = "";

        private String tagParam = "tag";

        private String trackedUrlTemplate = "";

        public ProgramConfig() {}

        public ProgramConfig(
            String merchant,
            String program,
            boolean enabled,
            String tag,
            String tagParam,
            String trackedUrlTemplate
        ) {
            this.merchant = merchant == null ? "" : merchant;
            this.program = program == null ? "" : program;
            this.enabled = enabled;
            this.tag = tag == null ? "" : tag;
            this.tagParam = tagParam == null || tagParam.isBlank() ? "tag" : tagParam;
            this.trackedUrlTemplate = trackedUrlTemplate == null ? "" : trackedUrlTemplate;
        }

        public String getMerchant() {
            return merchant;
        }

        public String merchant() {
            return merchant;
        }

        public void setMerchant(String merchant) {
            this.merchant = merchant == null ? "" : merchant;
        }

        public String getProgram() {
            return program;
        }

        public String program() {
            return program;
        }

        public void setProgram(String program) {
            this.program = program == null ? "" : program;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public boolean enabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getTag() {
            return tag;
        }

        public String tag() {
            return tag;
        }

        public void setTag(String tag) {
            this.tag = tag == null ? "" : tag;
        }

        public String getTagParam() {
            return tagParam;
        }

        public String tagParam() {
            return tagParam;
        }

        public void setTagParam(String tagParam) {
            this.tagParam = tagParam == null || tagParam.isBlank() ? "tag" : tagParam;
        }

        public String getTrackedUrlTemplate() {
            return trackedUrlTemplate;
        }

        public String trackedUrlTemplate() {
            return trackedUrlTemplate;
        }

        public void setTrackedUrlTemplate(String trackedUrlTemplate) {
            this.trackedUrlTemplate = trackedUrlTemplate == null ? "" : trackedUrlTemplate;
        }
    }
}
