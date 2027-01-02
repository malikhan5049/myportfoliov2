package com.okta.developer.mfg.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for natural-language search intent parsing. The model hook is disabled by default so deterministic
 * parsing runs with no external calls, network access or API keys.
 */
@ConfigurationProperties(prefix = "mfg.intent")
public record SearchIntentProperties(@DefaultValue("false") boolean modelHookEnabled) {}
