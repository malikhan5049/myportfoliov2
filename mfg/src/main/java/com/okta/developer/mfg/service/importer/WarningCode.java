package com.okta.developer.mfg.service.importer;

/**
 * The non-fatal defects a source row can carry. A warning never costs the row: an absent Arabic translation imports
 * with a null {@code title_ar}, and a card offer whose {@code card_keys} is empty still imports as an eligibility
 * rule with no card product, because the offer text is still the offer.
 */
public enum WarningCode {
    /** The row carried no Arabic title, so {@code title_ar} was stored as null rather than an empty string. */
    MISSING_ARABIC,
    /** A {@code CARD} eligibility rule named no {@code card_keys}, so it points at no card product. */
    CARD_WITHOUT_CARD_KEYS,
}
