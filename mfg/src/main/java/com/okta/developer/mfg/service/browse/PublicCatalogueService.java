package com.okta.developer.mfg.service.browse;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.CardProductRepository;
import com.okta.developer.mfg.repository.EligibilityRuleView;
import com.okta.developer.mfg.repository.OfferDetail;
import com.okta.developer.mfg.repository.OfferDetailRepository;
import com.okta.developer.mfg.repository.OfferMatch;
import com.okta.developer.mfg.repository.OfferMatchProfile;
import com.okta.developer.mfg.repository.OfferMatchRepository;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.repository.OfferTaxonomyView;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.service.matching.CityResolver;
import com.okta.developer.mfg.service.matching.MatchContext;
import com.okta.developer.mfg.service.matching.NearbyBusinessService;
import com.okta.developer.mfg.service.matching.OfferMatchOutcome;
import com.okta.developer.mfg.service.matching.OfferMatchService;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Read-only public catalogue: card products, sale seasons and the servable offer detail. All queries are delegated
 * to repositories; this service only maps entities to the public views and gives lists a deterministic id order.
 *
 * <p>The offer detail always carries the matching metadata of the offer ({@code brandKey}, from the offer profile)
 * whether or not the feature flags are on. Taxonomy fields are merged only when the taxonomy flag is enabled. A
 * match outcome is evaluated only when location context is supplied and nearby business matching is enabled; outside
 * that, or when an explicit branch/city restriction is not satisfied, the detail carries a null match,
 * {@code anchorType="NONE"} and a null distance with no synthetic anchor.
 */
@Service
public class PublicCatalogueService {

    private static final String ANCHOR_TYPE_NONE = "NONE";
    private static final int DEFAULT_RADIUS_METRES = 10_000;

    private static final Comparator<CardProduct> CARD_BY_ID = Comparator.comparing(
        CardProduct::getId,
        Comparator.nullsLast(Long::compareTo)
    );
    private static final Comparator<SaleSeason> SEASON_BY_ID = Comparator.comparing(
        SaleSeason::getId,
        Comparator.nullsLast(Long::compareTo)
    );

    private final CardProductRepository cardProducts;
    private final SaleSeasonRepository saleSeasons;
    private final OfferDetailRepository offerDetails;
    private final OfferLifecycleProperties properties;
    private final OfferTaxonomyService taxonomy;
    private final MfgFeatureProperties features;
    private final OfferMatchRepository matchRepository;
    private final NearbyBusinessService nearbyBusiness;
    private final OfferMatchService matchService;
    private final CityResolver cityResolver;

    public PublicCatalogueService(
        CardProductRepository cardProducts,
        SaleSeasonRepository saleSeasons,
        OfferDetailRepository offerDetails,
        OfferLifecycleProperties properties,
        OfferTaxonomyService taxonomy,
        MfgFeatureProperties features,
        OfferMatchRepository matchRepository,
        NearbyBusinessService nearbyBusiness,
        OfferMatchService matchService,
        CityResolver cityResolver
    ) {
        this.cardProducts = cardProducts;
        this.saleSeasons = saleSeasons;
        this.offerDetails = offerDetails;
        this.properties = properties;
        this.taxonomy = taxonomy;
        this.features = features;
        this.matchRepository = matchRepository;
        this.nearbyBusiness = nearbyBusiness;
        this.matchService = matchService;
        this.cityResolver = cityResolver;
    }

    public Flux<CardProductView> cardProducts() {
        return cardProducts.findAll().sort(CARD_BY_ID).map(PublicCatalogueService::toView);
    }

    public Mono<CardProductView> cardProduct(Long id) {
        return cardProducts.findById(id).map(PublicCatalogueService::toView);
    }

    public Flux<SaleSeasonView> saleSeasons() {
        return saleSeasons.findAll().sort(SEASON_BY_ID).map(PublicCatalogueService::toView);
    }

    public Mono<SaleSeasonView> saleSeason(Long id) {
        return saleSeasons.findById(id).map(PublicCatalogueService::toView);
    }

    public Mono<OfferDetail> offerDetail(Long offerId) {
        return offerDetail(offerId, null, null, null);
    }

    /**
     * Loads the servable detail for {@code offerId}, enriching it with taxonomy (when enabled), the offer profile's
     * {@code brandKey} and, when both coordinates are present and nearby business matching is enabled, the match
     * outcome evaluated against the nearby businesses within {@code radiusMetres}.
     */
    public Mono<OfferDetail> offerDetail(Long offerId, Double latitude, Double longitude, Integer radiusMetres) {
        boolean taxonomyEnabled = features.taxonomyEnabled();
        boolean matchingEnabled = features.nearbyBusinessMatchingEnabled();
        boolean hasContext = latitude != null && longitude != null && matchingEnabled;
        int effectiveRadius = radiusMetres == null ? DEFAULT_RADIUS_METRES : radiusMetres;
        return offerDetails
            .findServableById(offerId, properties.freshnessTtlDays())
            .flatMap(offer -> {
                Mono<OfferTaxonomyView> view = taxonomyEnabled
                    ? taxonomy.view(offer.id())
                    : Mono.just(OfferTaxonomyView.empty());
                Mono<OfferMatchProfile> profile = matchRepository.findProfile(offer.id());
                return Mono.zip(view, profile.defaultIfEmpty(emptyProfile(offer.id()))).flatMap(tuple -> {
                    OfferTaxonomyView taxonomyView = tuple.getT1();
                    OfferMatchProfile offeredProfile = tuple.getT2();
                    String brandKey = offeredProfile == null ? null : offeredProfile.brandKey();
                    if (!hasContext) {
                        return Mono.just(withContext(offer, taxonomyView, brandKey, null, ANCHOR_TYPE_NONE, null));
                    }
                    return resolveMatch(offer, taxonomyView, offeredProfile, brandKey, latitude, longitude, effectiveRadius);
                });
            });
    }

    private Mono<OfferDetail> resolveMatch(
        OfferDetail offer,
        OfferTaxonomyView taxonomyView,
        OfferMatchProfile profile,
        String brandKey,
        double latitude,
        double longitude,
        int radiusMetres
    ) {
        Mono<List<BusinessPlace>> places = nearbyBusiness
            .findWithinLocalBranches(latitude, longitude, radiusMetres)
            .onErrorResume(error -> Mono.just(List.of()))
            .defaultIfEmpty(List.of());
        Mono<Map<String, CityResolver.CityResolution>> cityResolutions = resolveCities(offer.cityKey(), latitude, longitude);
        return Mono.zip(places, cityResolutions).flatMap(tuple -> {
            MatchContext context = new MatchContext(
                latitude,
                longitude,
                radiusMetres,
                null,
                tuple.getT1(),
                tuple.getT2()
            );
            OfferMatchOutcome outcome = matchService.evaluate(toSummary(offer, brandKey), profile, context);
            if (outcome == null || !outcome.eligible()) {
                return Mono.just(withContext(offer, taxonomyView, brandKey, null, ANCHOR_TYPE_NONE, null));
            }
            String anchorType = outcome.anchorType() == null ? ANCHOR_TYPE_NONE : outcome.anchorType();
            return Mono.just(withContext(offer, taxonomyView, brandKey, outcome.match(), anchorType, outcome.distanceMetres()));
        });
    }

    private Mono<Map<String, CityResolver.CityResolution>> resolveCities(String cityKey, double latitude, double longitude) {
        if (cityKey == null || cityKey.isBlank()) {
            return Mono.just(Map.of());
        }
        return cityResolver
            .resolve(cityKey, latitude, longitude)
            .filter(Objects::nonNull)
            .map(resolution -> Map.of(cityKey, resolution))
            .defaultIfEmpty(Map.of());
    }

    private static OfferMatchProfile emptyProfile(Long offerId) {
        return new OfferMatchProfile(offerId, null, null, null, List.of());
    }

    private static OfferSummary toSummary(OfferDetail offer, String brandKey) {
        EligibilityRuleView primary = offer.eligibility() == null
            ? null
            : offer.eligibility().stream().filter(Objects::nonNull).findFirst().orElse(null);
        return new OfferSummary(
            offer.id(),
            offer.offerKey(),
            offer.titleEn(),
            offer.titleAr(),
            offer.summaryEn(),
            offer.summaryAr(),
            offer.category(),
            offer.channel(),
            offer.condition(),
            offer.price(),
            offer.originalPrice(),
            offer.currency(),
            offer.flyerUrl(),
            offer.flyerPages(),
            offer.merchantSlug(),
            offer.merchantNameEn(),
            offer.merchantNameAr(),
            offer.branchId(),
            offer.branchAddressEn(),
            offer.branchCity(),
            null,
            offer.sourceUrl(),
            offer.lastVerifiedAt(),
            offer.confidence(),
            offer.deepLink(),
            primary == null ? null : primary.kind(),
            primary == null ? null : primary.textEn(),
            primary == null ? null : primary.textAr(),
            null,
            null,
            offer.branchLatitude(),
            offer.branchLongitude(),
            offer.promoCode(),
            offer.benefitType(),
            offer.benefitValue(),
            offer.countryCode(),
            offer.marketScope(),
            offer.cityKey(),
            offer.sourceName(),
            offer.sourceLicense(),
            offer.sourceAttributionUrl(),
            null,
            null,
            offer.lastObservedAt(),
            null,
            offer.categoryPaths(),
            offer.categoryTerms(),
            offer.offerTypes(),
            brandKey,
            offer.match(),
            offer.anchorType(),
            offer.affiliateProgram(),
            offer.affiliateDisclosure()
        );
    }

    private static OfferDetail withContext(
        OfferDetail offer,
        OfferTaxonomyView view,
        String brandKey,
        OfferMatch match,
        String anchorType,
        Double distanceMetres
    ) {
        return new OfferDetail(
            offer.id(),
            offer.offerKey(),
            offer.titleEn(),
            offer.titleAr(),
            offer.summaryEn(),
            offer.summaryAr(),
            offer.category(),
            offer.channel(),
            offer.condition(),
            offer.price(),
            offer.originalPrice(),
            offer.currency(),
            offer.flyerUrl(),
            offer.flyerPages(),
            offer.sourceUrl(),
            offer.lastVerifiedAt(),
            offer.deepLink(),
            offer.confidence(),
            offer.merchantId(),
            offer.merchantSlug(),
            offer.merchantNameEn(),
            offer.merchantNameAr(),
            offer.merchantWebsite(),
            offer.merchantPhone(),
            offer.merchantAppUrl(),
            offer.merchantLogoUrl(),
            offer.branchId(),
            offer.branchCity(),
            offer.branchAddressEn(),
            offer.branchAddressAr(),
            offer.branchHours(),
            offer.branchLatitude(),
            offer.branchLongitude(),
            offer.eligibility(),
            offer.windows(),
            offer.promoCode(),
            offer.benefitType(),
            offer.benefitValue(),
            offer.countryCode(),
            offer.marketScope(),
            offer.cityKey(),
            offer.sourceName(),
            offer.sourceLicense(),
            offer.sourceAttributionUrl(),
            offer.lastObservedAt(),
            view.categoryPaths(),
            view.categoryTerms(),
            view.offerTypes(),
            brandKey,
            match,
            anchorType,
            distanceMetres,
            offer.affiliateProgram(),
            offer.affiliateDisclosure()
        );
    }

    private static CardProductView toView(CardProduct product) {
        return new CardProductView(
            product.getId(),
            product.getIssuer(),
            product.getName(),
            null,
            product.getNetwork(),
            product.getType(),
            product.getTier(),
            product.getImageUrl()
        );
    }

    private static SaleSeasonView toView(SaleSeason season) {
        return new SaleSeasonView(
            season.getId(),
            season.getKey(),
            season.getNameEn(),
            season.getNameAr(),
            season.getStartDate(),
            season.getEndDate(),
            season.getRegion(),
            season.getConfidence(),
            season.getSourceUrl(),
            season.getLastVerifiedAt()
        );
    }
}
