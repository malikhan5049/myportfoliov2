package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;

/**
 * One eligibility rule of an offer, with its resolved card product and programme names and its D22 pipe-list scope
 * columns exposed as stored (pipe-list OR within a field, AND across fields).
 */
public record EligibilityRuleView(
    Long id,
    EligibilityKind kind,
    Long cardProductId,
    String cardProductNameEn,
    String cardIssuer,
    String cardNetwork,
    String cardType,
    Long programmeId,
    String programmeName,
    String textEn,
    String textAr
) {}
