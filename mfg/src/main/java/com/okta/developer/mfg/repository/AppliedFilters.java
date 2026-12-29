package com.okta.developer.mfg.repository;

import java.util.List;

/** The filters a search actually applied, echoed back so a client can render active chips. */
public record AppliedFilters(
    List<String> category,
    List<String> offerTypes,
    List<Long> merchantIds,
    List<String> issuers
) {}
