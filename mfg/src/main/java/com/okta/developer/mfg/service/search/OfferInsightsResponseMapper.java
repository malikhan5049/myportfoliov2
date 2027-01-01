package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.repository.FacetEntry;
import com.okta.developer.mfg.repository.OfferInsightsAggregate;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Maps a repository aggregate to the public insights response. Shared by the live aggregation path and the snapshot
 * refresh so both produce identical payloads. When the taxonomy feature flag is off the response carries empty
 * category and offer-type lists.
 */
final class OfferInsightsResponseMapper {

    static final String SCOPE_ALL_ACTIVE = "ALL_ACTIVE";

    private OfferInsightsResponseMapper() {}

    static OfferInsightsResponse toResponse(OfferInsightsAggregate aggregate, boolean taxonomyEnabled, Clock clock) {
        List<OfferInsightsResponse.BankInsight> banks =
            aggregate.banks() == null
                ? List.of()
                : aggregate
                      .banks()
                      .stream()
                      .map(row -> new OfferInsightsResponse.BankInsight(row.issuer(), row.offerCount(), row.cardCount()))
                      .toList();
        List<OfferInsightsResponse.StoreInsight> stores =
            aggregate.stores() == null
                ? List.of()
                : aggregate
                      .stores()
                      .stream()
                      .map(row ->
                          new OfferInsightsResponse.StoreInsight(
                              row.merchantId(),
                              row.merchantSlug(),
                              row.brandKey(),
                              row.nameEn(),
                              row.nameAr(),
                              row.offerCount()
                          )
                      )
                      .toList();
        List<OfferInsightsResponse.TermInsight> categories = taxonomyEnabled ? toTerms(aggregate.categories()) : List.of();
        List<OfferInsightsResponse.TermInsight> offerTypes = taxonomyEnabled ? toTerms(aggregate.offerTypes()) : List.of();
        Instant asOf = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        return new OfferInsightsResponse(
            SCOPE_ALL_ACTIVE,
            asOf,
            aggregate.totalOffers(),
            stores.size(),
            banks.size(),
            banks,
            stores,
            categories,
            offerTypes
        );
    }

    private static List<OfferInsightsResponse.TermInsight> toTerms(List<FacetEntry> entries) {
        if (entries == null) {
            return List.of();
        }
        return entries
            .stream()
            .map(entry -> new OfferInsightsResponse.TermInsight(entry.code(), entry.count()))
            .toList();
    }
}
