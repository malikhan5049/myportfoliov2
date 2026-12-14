package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.SourceTier;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Builds complete {@link OfferDraft}s for the import tests. Every draft points at merchant slug {@code equal-cafe} -
 * a seed merchant with no branch - with {@code channel = IN_STORE} and no coordinates, so it is merchant-wide and
 * can never change another integration test's radius counts. Every Arabic field is null, so a draft takes the same
 * empty-Arabic path all 55 seed rows take.
 */
public final class Drafts {

    private static final LocalDate VERIFIED = LocalDate.of(2026, 12, 13);

    private Drafts() {}

    public static OfferDraft of(String offerKey, SourceTier tier) {
        return build(offerKey, tier, EligibilityKind.CARD, List.of(), null);
    }

    public static OfferDraft withCardKey(String offerKey, String cardKey) {
        return build(offerKey, SourceTier.SEED, EligibilityKind.CARD, List.of(cardKey), null);
    }

    private static OfferDraft build(String offerKey, SourceTier tier, EligibilityKind kind, List<String> cardKeys, String programmeKey) {
        return new OfferDraft(
            offerKey,
            tier,
            URI.create("https://example.test/offers/" + offerKey),
            VERIFIED,
            "equal-cafe",
            "Equal Cafe",
            null,
            OfferCategory.DINING,
            OfferChannel.IN_STORE,
            "Probe offer",
            null,
            null,
            null,
            OfferCondition.SERVICE,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            kind,
            cardKeys,
            programmeKey,
            "Probe eligibility",
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            OfferConfidence.MEDIUM,
            null
        );
    }
}
