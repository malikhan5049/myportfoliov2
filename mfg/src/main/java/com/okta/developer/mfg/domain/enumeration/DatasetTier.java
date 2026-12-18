package com.okta.developer.mfg.domain.enumeration;

/**
 * The dataset tier of an offer: {@code CORE} is the strict demo dataset served on the consumer surface,
 * {@code BACKGROUND} is calibration/admin-only data imported with warnings.
 */
public enum DatasetTier {
    CORE,
    BACKGROUND,
}
