package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * One nearby search: its centre, its radius and the optional browse, market, paging and taxonomy filters.
 *
 * <p>Null collection components are normalised in the compact constructor so the persistence layer can test
 * emptiness instead of null, a blank {@code q} becomes {@code null} - a whitespace-only search term is no term at
 * all - and a negative {@code offset} becomes {@code 0}. The legacy single {@code cardProductId} is kept as its own
 * component for record accessor compatibility; {@link #effectiveCardProductIds()} folds it into the multi-card list
 * without mutating either accessor.
 *
 * <p>{@code countryCode} is the market resolved from the centre (empty when outside every GCC box) and
 * {@code cityKeys} are the registry cities within the radius of the centre. Newer taxonomy and matching filters
 * ({@code categoryCodes}, {@code offerTypeCodes}, {@code brandKeys}) are carried here for later tasks; the current
 * candidate query accepts and ignores them for now.
 *
 * <p>It lives in the persistence package because the spatial query owns its vocabulary: the ArchUnit layering rule
 * allows repository to use repository and service to use repository, but never repository to use service.
 */
public record NearbyQuery(
    double latitude,
    double longitude,
    int radiusMetres,
    EligibilityKind eligibilityKind,
    Long cardProductId,
    int limit,
    Set<OfferCategory> categories,
    String q,
    List<Long> cardProductIds,
    String countryCode,
    Set<String> cityKeys,
    int offset,
    Set<String> categoryCodes,
    Set<String> offerTypeCodes,
    Set<Long> merchantIds,
    Set<String> brandKeys,
    Set<String> issuers,
    Set<String> appliedCategoryCodes,
    Set<String> appliedOfferTypeCodes,
    BigDecimal minPrice,
    BigDecimal maxPrice
) {
    /** Compatibility constructor matching the previous 19-component canonical signature: no price bounds. */
    public NearbyQuery(
        double latitude,
        double longitude,
        int radiusMetres,
        EligibilityKind eligibilityKind,
        Long cardProductId,
        int limit,
        Set<OfferCategory> categories,
        String q,
        List<Long> cardProductIds,
        String countryCode,
        Set<String> cityKeys,
        int offset,
        Set<String> categoryCodes,
        Set<String> offerTypeCodes,
        Set<Long> merchantIds,
        Set<String> brandKeys,
        Set<String> issuers,
        Set<String> appliedCategoryCodes,
        Set<String> appliedOfferTypeCodes
    ) {
        this(
            latitude,
            longitude,
            radiusMetres,
            eligibilityKind,
            cardProductId,
            limit,
            categories,
            q,
            cardProductIds,
            countryCode,
            cityKeys,
            offset,
            categoryCodes,
            offerTypeCodes,
            merchantIds,
            brandKeys,
            issuers,
            appliedCategoryCodes,
            appliedOfferTypeCodes,
            null,
            null
        );
    }

    /** Compatibility constructor: the echoed applied filters mirror the filter codes until Task 7 supplies them. */
    public NearbyQuery(
        double latitude,
        double longitude,
        int radiusMetres,
        EligibilityKind eligibilityKind,
        Long cardProductId,
        int limit,
        Set<OfferCategory> categories,
        String q,
        List<Long> cardProductIds,
        String countryCode,
        Set<String> cityKeys,
        int offset,
        Set<String> categoryCodes,
        Set<String> offerTypeCodes,
        Set<Long> merchantIds,
        Set<String> brandKeys,
        Set<String> issuers
    ) {
        this(
            latitude,
            longitude,
            radiusMetres,
            eligibilityKind,
            cardProductId,
            limit,
            categories,
            q,
            cardProductIds,
            countryCode,
            cityKeys,
            offset,
            categoryCodes,
            offerTypeCodes,
            merchantIds,
            brandKeys,
            issuers,
            categoryCodes,
            offerTypeCodes
        );
    }

    /** Compatibility constructor for the pre-market browse shape: no country or city scope. */
    public NearbyQuery(
        double latitude,
        double longitude,
        int radiusMetres,
        EligibilityKind eligibilityKind,
        Long cardProductId,
        int limit,
        Set<OfferCategory> categories,
        String q,
        List<Long> cardProductIds
    ) {
        this(
            latitude,
            longitude,
            radiusMetres,
            eligibilityKind,
            cardProductId,
            limit,
            categories,
            q,
            cardProductIds,
            "",
            Set.of()
        );
    }

    /** Pre-browse compatibility constructor: no category, text or multi-card filters. */
    public NearbyQuery(
        double latitude,
        double longitude,
        int radiusMetres,
        EligibilityKind eligibilityKind,
        Long cardProductId,
        int limit
    ) {
        this(
            latitude,
            longitude,
            radiusMetres,
            eligibilityKind,
            cardProductId,
            limit,
            Set.of(),
            null,
            List.of(),
            "",
            Set.of()
        );
    }

    /** Compatibility constructor for the pre-Task-3 shape: no offset, taxonomy, merchant, brand or issuer filters. */
    public NearbyQuery(
        double latitude,
        double longitude,
        int radiusMetres,
        EligibilityKind eligibilityKind,
        Long cardProductId,
        int limit,
        Set<OfferCategory> categories,
        String q,
        List<Long> cardProductIds,
        String countryCode,
        Set<String> cityKeys
    ) {
        this(
            latitude,
            longitude,
            radiusMetres,
            eligibilityKind,
            cardProductId,
            limit,
            categories,
            q,
            cardProductIds,
            countryCode,
            cityKeys,
            0,
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of(),
            Set.of()
        );
    }

    public NearbyQuery {
        categories = categories == null ? Set.of() : Set.copyOf(categories);
        cardProductIds = cardProductIds == null ? List.of() : List.copyOf(cardProductIds);
        String trimmed = q == null ? null : q.trim();
        q = trimmed == null || trimmed.isEmpty() ? null : trimmed;
        countryCode = countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT);
        cityKeys = cityKeys == null ? Set.of() : Set.copyOf(cityKeys);
        offset = Math.max(offset, 0);
        categoryCodes = categoryCodes == null ? Set.of() : Set.copyOf(categoryCodes);
        offerTypeCodes = offerTypeCodes == null ? Set.of() : Set.copyOf(offerTypeCodes);
        merchantIds = merchantIds == null ? Set.of() : Set.copyOf(merchantIds);
        brandKeys = brandKeys == null ? Set.of() : Set.copyOf(brandKeys);
        issuers = issuers == null ? Set.of() : Set.copyOf(issuers);
        appliedCategoryCodes = appliedCategoryCodes == null ? Set.copyOf(categoryCodes) : Set.copyOf(appliedCategoryCodes);
        appliedOfferTypeCodes = appliedOfferTypeCodes == null ? Set.copyOf(offerTypeCodes) : Set.copyOf(appliedOfferTypeCodes);
    }

    /**
     * The card products the request filters on: the explicit multi-card list plus the legacy single id when it is
     * present, de-duplicated in insertion order. Never mutates {@link #cardProductIds()} or {@link #cardProductId()}.
     */
    public List<Long> effectiveCardProductIds() {
        LinkedHashSet<Long> ids = new LinkedHashSet<>(cardProductIds);
        if (cardProductId != null) {
            ids.add(cardProductId);
        }
        return List.copyOf(ids);
    }

    /** Returns the same query with a different result limit, keeping every other component. */
    public NearbyQuery withLimit(int newLimit) {
        return new NearbyQuery(
            latitude,
            longitude,
            radiusMetres,
            eligibilityKind,
            cardProductId,
            newLimit,
            categories,
            q,
            cardProductIds,
            countryCode,
            cityKeys,
            offset,
            categoryCodes,
            offerTypeCodes,
            merchantIds,
            brandKeys,
            issuers,
            appliedCategoryCodes,
            appliedOfferTypeCodes,
            minPrice,
            maxPrice
        );
    }

    /** Returns the same query with a different paging offset, keeping every other component. */
    public NearbyQuery withOffset(int newOffset) {
        return new NearbyQuery(
            latitude,
            longitude,
            radiusMetres,
            eligibilityKind,
            cardProductId,
            limit,
            categories,
            q,
            cardProductIds,
            countryCode,
            cityKeys,
            newOffset,
            categoryCodes,
            offerTypeCodes,
            merchantIds,
            brandKeys,
            issuers,
            appliedCategoryCodes,
            appliedOfferTypeCodes,
            minPrice,
            maxPrice
        );
    }
}
