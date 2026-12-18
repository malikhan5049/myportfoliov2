package com.okta.developer.mfg.service.browse;

import java.time.LocalDate;

/**
 * The public sale-season view: display fields of one seasonal sales period.
 */
public record SaleSeasonView(
    Long id,
    String key,
    String nameEn,
    String nameAr,
    LocalDate startDate,
    LocalDate endDate,
    String region
) {}
