package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.enumeration.DatasetTier;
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
import java.time.ZoneOffset;
import java.util.List;

/**
 * Builds complete {@link OfferDraft}s for the import tests. Most drafts point at merchant slug {@code equal-cafe} -
 * a seed merchant with no branch - with {@code channel = IN_STORE} and no coordinates, so they are merchant-wide
 * and can never change another integration test's radius counts. Every Arabic field is null, so a draft takes the
 * same empty-Arabic path all 55 seed rows take.
 *
 * <p>The two expiry probes are the exception: they carry coordinates of their own, which the importer turns into a
 * branch at that spot, so they resolve only for a query centred on it. They are {@link SourceTier#AFFILIATE} on
 * purpose: a run only withdraws the tiers it contained rows for, so importing them cannot retire the SEED offers
 * a spatial test is counting.
 */
public final class Drafts {

    private static final LocalDate VERIFIED = LocalDate.of(2026, 12, 13);
    private static final double FAR_LATITUDE = 25.05;
    private static final double FAR_LONGITUDE = 46.05;
    private static final double MULTI_CARD_LATITUDE = 26.35;
    private static final double MULTI_CARD_LONGITUDE = 47.35;

    private Drafts() {}

    public static OfferDraft of(String offerKey, SourceTier tier) {
        return build(offerKey, tier, EligibilityKind.CARD, List.of(), null, uri(offerKey), VERIFIED, null, null, null, null, null);
    }

    public static OfferDraft withCardKey(String offerKey, String cardKey) {
        return build(
            offerKey,
            SourceTier.SEED,
            DatasetTier.CORE,
            EligibilityKind.CARD,
            List.of(cardKey),
            null,
            uri(offerKey),
            VERIFIED,
            null,
            null,
            null,
            null,
            null
        );
    }

    /** Bypasses the adapter, so the service's own re-assertion of the servability rule is what is under test. */
    public static OfferDraft withSourceUrl(String offerKey, String url) {
        return build(
            offerKey,
            SourceTier.SEED,
            EligibilityKind.CARD,
            List.of(),
            null,
            URI.create(url),
            VERIFIED,
            null,
            null,
            null,
            null,
            null
        );
    }

    /** Bypasses the adapter, so the service's own re-assertion of the servability rule is what is under test. */
    public static OfferDraft withVerifiedAt(String offerKey, LocalDate verifiedAt) {
        return build(
            offerKey,
            SourceTier.SEED,
            EligibilityKind.CARD,
            List.of(),
            null,
            uri(offerKey),
            verifiedAt,
            null,
            null,
            null,
            null,
            null
        );
    }

    /** An offer whose window has already passed: expiry is read-time, so the row must survive with its status. */
    public static OfferDraft withValidTo(String offerKey, LocalDate validTo) {
        return build(
            offerKey,
            SourceTier.SEED,
            EligibilityKind.CARD,
            List.of(),
            null,
            uri(offerKey),
            VERIFIED,
            validTo,
            null,
            null,
            null,
            null
        );
    }

    /**
     * A probe whose window ended yesterday, placed about 40 km from central Riyadh at coordinates no seed branch
     * occupies. The importer creates a branch there from the draft's own coordinates, so it is branch-specific and
     * can never appear in a radius counted from the seed branches.
     */
    public static OfferDraft expiredFarAway(String offerKey) {
        return farAwayProbe(offerKey, LocalDate.now(ZoneOffset.UTC).minusDays(1));
    }

    /** The same probe with a window that runs until tomorrow, so the expiry predicate must keep it. */
    public static OfferDraft validUntilFarAway(String offerKey) {
        return farAwayProbe(offerKey, LocalDate.now(ZoneOffset.UTC).plusDays(1));
    }

    /**
     * An offer unlocked by several cards, placed at coordinates only its own query reaches. It is
     * {@link SourceTier#PARTNER} because no other test puts a row in that tier: a run withdraws the tiers it
     * contained rows for, so importing it can neither retire a SEED offer nor disturb an AFFILIATE probe.
     */
    public static OfferDraft withCardKeys(String offerKey, List<String> cardKeys) {
        return build(
            offerKey,
            SourceTier.PARTNER,
            EligibilityKind.CARD,
            cardKeys,
            null,
            uri(offerKey),
            VERIFIED,
            null,
            "multi-card-probe-merchant",
            "Multi Card Probe",
            MULTI_CARD_LATITUDE,
            MULTI_CARD_LONGITUDE
        );
    }

    private static OfferDraft farAwayProbe(String offerKey, LocalDate validTo) {
        return build(
            offerKey,
            SourceTier.AFFILIATE,
            EligibilityKind.CARD,
            List.of(),
            null,
            uri(offerKey),
            VERIFIED,
            validTo,
            "barbar",
            "Barbar",
            FAR_LATITUDE,
            FAR_LONGITUDE
        );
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
        LocalDate validTo,
        String merchantSlug,
        String merchantName,
        Double latitude,
        Double longitude
    ) {
        return build(
            offerKey,
            tier,
            DatasetTier.BACKGROUND,
            kind,
            cardKeys,
            programmeKey,
            sourceUrl,
            verifiedAt,
            validTo,
            merchantSlug,
            merchantName,
            latitude,
            longitude
        );
    }

    private static OfferDraft build(
        String offerKey,
        SourceTier tier,
        DatasetTier datasetTier,
        EligibilityKind kind,
        List<String> cardKeys,
        String programmeKey,
        URI sourceUrl,
        LocalDate verifiedAt,
        LocalDate validTo,
        String merchantSlug,
        String merchantName,
        Double latitude,
        Double longitude
    ) {
        boolean placed = latitude != null && longitude != null;
        return new OfferDraft(
            offerKey,
            tier,
            datasetTier,
            sourceUrl,
            verifiedAt,
            merchantSlug == null ? "equal-cafe" : merchantSlug,
            merchantName == null ? "Equal Cafe" : merchantName,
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
            placed ? "Riyadh" : null,
            null,
            null,
            latitude,
            longitude,
            null,
            null,
            null,
            null,
            kind,
            cardKeys,
            List.of(),
            List.of(),
            List.of(),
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
