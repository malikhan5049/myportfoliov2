package com.okta.developer.mfg.web.rest.errors;

/** Raised when a request uses a feature whose feature flag is disabled; maps to HTTP 400 with {@code errorKey}. */
public class FeatureDisabledException extends RuntimeException {

    private final String errorKey;

    public FeatureDisabledException(String errorKey) {
        super(errorKey);
        this.errorKey = errorKey;
    }

    public String errorKey() {
        return errorKey;
    }
}