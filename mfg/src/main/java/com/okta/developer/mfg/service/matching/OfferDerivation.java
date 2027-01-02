package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.OfferBrandRow;
import com.okta.developer.mfg.repository.OfferMatchTermRow;
import java.util.List;

/** Derived brand evidence and normalised match terms for one offer. */
public record OfferDerivation(String brandKey, List<OfferBrandRow> brands, List<OfferMatchTermRow> terms) {}
