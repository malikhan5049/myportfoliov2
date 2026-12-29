package com.okta.developer.mfg.service.matching;

/**
 * Signals that an Overpass response body could not be understood as an Overpass JSON document. Callers treat this
 * as a provider failure; it is not thrown for individual malformed elements, which are skipped instead.
 */
public class OverpassResponseException extends RuntimeException {

    public OverpassResponseException(String message) {
        super(message);
    }

    public OverpassResponseException(String message, Throwable cause) {
        super(message, cause);
    }
}
