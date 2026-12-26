package com.okta.developer.mfg.service.timing;

/**
 * Why a timing answer was returned: the rung of the timing ladder that produced it.
 */
public enum TimingReasonCode {
    SALE_SEASON_ACTIVE,
    SALE_SEASON_UPCOMING,
    OFFER_WINDOW_CURRENT,
    OFFER_WINDOW_NEXT,
    NO_SIGNAL,
}
