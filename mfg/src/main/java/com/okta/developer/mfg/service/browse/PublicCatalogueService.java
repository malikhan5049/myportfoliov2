package com.okta.developer.mfg.service.browse;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.repository.CardProductRepository;
import com.okta.developer.mfg.repository.OfferDetail;
import com.okta.developer.mfg.repository.OfferDetailRepository;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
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

    public PublicCatalogueService(
        CardProductRepository cardProducts,
        SaleSeasonRepository saleSeasons,
        OfferDetailRepository offerDetails,
        OfferLifecycleProperties properties
    ) {
        this.cardProducts = cardProducts;
        this.saleSeasons = saleSeasons;
        this.offerDetails = offerDetails;
        this.properties = properties;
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
        return offerDetails.findServableById(offerId, properties.freshnessTtlDays());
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
