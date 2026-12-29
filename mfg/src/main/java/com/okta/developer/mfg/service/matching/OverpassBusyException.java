package com.okta.developer.mfg.service.matching;

/** Raised when the local Overpass rate limiter refuses to start another provider request. */
public class OverpassBusyException extends RuntimeException {

    public OverpassBusyException(String reason) {
        super(reason);
    }
}
