package com.okta.developer.mfg.service.identity;

/** Outcome of {@code POST /api/identity/merge}: the caller's subject, whether rows moved, and why not if they didn't. */
public record MergeResponse(String status, String userKey, boolean merged) {
    public static final String MERGED = "MERGED";
    public static final String ALREADY_MERGED = "ALREADY_MERGED";
    public static final String NO_ANONYMOUS_KEY = "NO_ANONYMOUS_KEY";
}
