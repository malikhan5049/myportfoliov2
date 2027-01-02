package com.okta.developer.mfg.service.weekend;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Response of {@code GET /api/offers/weekend-plans}: request metadata echoed back plus the generated plans.
 *
 * <p>{@code categories} are the requested v1 categories in canonical order; {@code missingCategories} are requested
 * categories with no qualifying live offer for the window. {@code withinBudget} is null when no budget was supplied or
 * when no plan has complete cost data; otherwise true when at least one plan fits the budget.
 */
public record WeekendPlanResponse(
    Instant generatedAt,
    Instant windowStart,
    Instant windowEnd,
    int radiusKm,
    List<String> categories,
    List<String> missingCategories,
    BigDecimal budget,
    Boolean withinBudget,
    Integer familySize,
    List<String> kidsAgeBands,
    List<Plan> plans
) {
    /**
     * One generated weekend outing plan: an ordered, geographically clustered list of stops plus estimated totals.
     *
     * <p>{@code totalEstimatedCost} and {@code totalEstimatedSaving} sum the known stop values and stay null when no
     * stop has a known value; {@code costComplete}/{@code savingComplete} are true only when every stop has that value.
     * Prices are never invented. {@code withinBudget} is null when no budget was requested or when
     * {@code costComplete} is false. {@code currency} is the shared stop currency when all stops agree, otherwise null.
     */
    public record Plan(
        int planNumber,
        List<Stop> stops,
        BigDecimal totalEstimatedCost,
        BigDecimal totalEstimatedSaving,
        int totalDistanceMetres,
        boolean costComplete,
        boolean savingComplete,
        Boolean withinBudget,
        String currency
    ) {}

    /**
     * One stop in a weekend plan. {@code offerId}/{@code offerKey} identify the primary offer; when offers explicitly
     * allow stacking, {@code stackedOfferKeys} lists the additional combined offer keys. {@code distanceFromPreviousStopMetres}
     * is null for the first stop and the Haversine distance from the previous stop otherwise. Savings are estimates.
     */
    public record Stop(
        int order,
        WeekendCategory category,
        Long offerId,
        String offerKey,
        String titleEn,
        String titleAr,
        String summaryEn,
        String summaryAr,
        String merchantSlug,
        String merchantNameEn,
        String merchantNameAr,
        Long branchId,
        String branchAddressEn,
        String branchCity,
        Double branchLatitude,
        Double branchLongitude,
        Integer distanceFromUserMetres,
        Integer distanceFromPreviousStopMetres,
        LocalDate validFrom,
        LocalDate validTo,
        boolean expiresDuringWindow,
        Instant lastVerifiedAt,
        String sourceUrl,
        String deepLink,
        BigDecimal estimatedCost,
        BigDecimal estimatedSaving,
        String currency,
        String eligibilityKind,
        String eligibilityTextEn,
        String eligibilityTextAr,
        boolean stackable,
        String stackingNote,
        String stackingNoteCode,
        List<String> stackedOfferKeys
    ) {}
}
