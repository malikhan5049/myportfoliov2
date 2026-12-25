package com.okta.developer.mfg.service.calendar;

import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.service.timing.TimingAnswerView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** One calendar month offer with its expanded, de-duplicated occurrences and timing answer. */
public record CalendarOfferView(
    Long id,
    String offerKey,
    String titleEn,
    String titleAr,
    String summaryEn,
    String summaryAr,
    OfferCategory category,
    OfferChannel channel,
    BigDecimal price,
    BigDecimal originalPrice,
    String currency,
    String merchantNameEn,
    String merchantNameAr,
    String branchCity,
    String eligibilityTextEn,
    String eligibilityTextAr,
    String sourceUrl,
    Instant lastVerifiedAt,
    OfferConfidence confidence,
    Long branchId,
    Double distanceMetres,
    List<CalendarOccurrenceView> occurrences,
    TimingAnswerView timing
) {}
