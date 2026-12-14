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
        return build(offerKey, tier, EligibilityKind.CARD, List.of(), null, uri(offerKey), VERIFIED, null);
    }

    public static OfferDraft withCardKey(String offerKey, String cardKey) {
        return build(offerKey, SourceTier.SEED, EligibilityKind.CARD, List.of(cardKey), null, uri(offerKey), VERIFIED, null);
    }

    /** Bypasses the adapter, so the service's own re-assertion of the servability rule is what is under test. */
    public static OfferDraft withSourceUrl(String offerKey, String url) {
        return build(offerKey, SourceTier.SEED, EligibilityKind.CARD, List.of(), null, URI.create(url), VERIFIED, null);
    }

    /** Bypasses the adapter, so the service's own re-assertion of the servability rule is what is under test. */
    public static OfferDraft withVerifiedAt(String offerKey, LocalDate verifiedAt) {
        return build(offerKey, SourceTier.SEED, EligibilityKind.CARD, List.of(), null, uri(offerKey), verifiedAt, null);
    }

    /** An offer whose window has already passed: expiry is read-time, so the row must survive with its status. */
    public static OfferDraft withValidTo(String offerKey, LocalDate validTo) {
        return build(offerKey, SourceTier.SEED, EligibilityKind.CARD, List.of(), null, uri(offerKey), VERIFIED, validTo);
    }

    private static URI uri(String offerKey) {
        return URI.create("https://example.test/offers/" + offerKey);
    }

    private static OfferDraft build(
        String offerKey,
        SourceTier tier,
        EligibilityKind kind,
        List<String> cardKeys,
        String programmeKey,
        URI sourceUrl,
        LocalDate verifiedAt,
        LocalDate validTo
    ) {
        return new OfferDraft(
            offerKey,
            tier,
            sourceUrl,
            verifiedAt,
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
            validTo,
            null,
            null,
            null,
            null,
            OfferConfidence.MEDIUM,
            null
        );
    }
}
