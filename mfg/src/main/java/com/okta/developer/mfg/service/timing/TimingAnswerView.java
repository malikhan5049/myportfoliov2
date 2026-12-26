package com.okta.developer.mfg.service.timing;

import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import java.time.LocalDate;

/**
 * Public timing answer for an offer, evaluated in {@code Asia/Riyadh}.
 */
public record TimingAnswerView(
    Long offerId,
    TimingAnswer answer,
    LocalDate waitUntil,
    TimingReasonCode reasonCode,
    String seasonKey,
    String seasonNameEn,
    String seasonNameAr,
    OfferConfidence confidence,
    LocalDate evaluatedOn
) {}
