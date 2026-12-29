package com.okta.developer.mfg.service.browse;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.repository.CardProductRepository;
import com.okta.developer.mfg.repository.OfferDetail;
import com.okta.developer.mfg.repository.OfferDetailRepository;
import com.okta.developer.mfg.repository.OfferTaxonomyView;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.service.taxonomy.OfferTaxonomyService;
import java.util.Comparator;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Read-only public catalogue: card products, sale seasons and the servable offer detail. All queries are delegated
 * to repositories; this service only maps entities to the public views and gives lists a deterministic id order.
 */
@Service
public class PublicCatalogueService {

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

    public PublicCatalogueService(
        CardProductRepository cardProducts,
        SaleSeasonRepository saleSeasons,
        OfferDetailRepository offerDetails,
        OfferLifecycleProperties properties,
        OfferTaxonomyService taxonomy,
        MfgFeatureProperties features
    ) {
        this.cardProducts = cardProducts;
        this.saleSeasons = saleSeasons;
        this.offerDetails = offerDetails;
        this.properties = properties;
        this.taxonomy = taxonomy;
        this.features = features;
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
        Mono<OfferDetail> detail = offerDetails.findServableById(offerId, properties.freshnessTtlDays());
        if (!features.taxonomyEnabled()) {
            return detail;
        }
        return detail.flatMap(offer -> taxonomy.view(offer.id()).map(view -> withTaxonomy(offer, view)));
    }

    private static OfferDetail withTaxonomy(OfferDetail offer, OfferTaxonomyView view) {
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
            offer.brandKey(),
            offer.match(),
            offer.anchorType(),
            offer.distanceMetres()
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