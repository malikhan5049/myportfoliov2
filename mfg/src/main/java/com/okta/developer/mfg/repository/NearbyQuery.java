package com.okta.developer.mfg.repository;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * One nearby search: its centre, its radius and the optional browse filters.
 *
 * <p>Null collection components are normalised in the compact constructor so the persistence layer can test
 * emptiness instead of null, and a blank {@code q} becomes {@code null} - a whitespace-only search term is no
 * term at all. The legacy single {@code cardProductId} is kept as its own component for record accessor
 * compatibility; {@link #effectiveCardProductIds()} folds it into the multi-card list without mutating either
 * accessor.
 *
 * <p>{@code countryCode} is the market resolved from the centre (empty when outside every GCC box) and
 * {@code cityKeys} are the registry cities within the radius of the centre; both narrow the online and city-scoped
 * paths respectively. They are carried on the query so the repository can bind them without knowing about the
 * registry.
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
    Set<String> cityKeys
) {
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

    public NearbyQuery {
        categories = categories == null ? Set.of() : Set.copyOf(categories);
        cardProductIds = cardProductIds == null ? List.of() : List.copyOf(cardProductIds);
        String trimmed = q == null ? null : q.trim();
        q = trimmed == null || trimmed.isEmpty() ? null : trimmed;
        countryCode = countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT);
        cityKeys = cityKeys == null ? Set.of() : Set.copyOf(cityKeys);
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
            cityKeys
        );
    }
}
