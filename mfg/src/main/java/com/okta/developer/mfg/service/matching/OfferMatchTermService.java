package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.config.MfgFeatureProperties;
import com.okta.developer.mfg.repository.BrandRepository;
import com.okta.developer.mfg.repository.OfferMatchRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Re-derives and persists an offer's brand rows, match terms and merchant brand key. The feature flag gates
 * serving behaviour, not derived data, so derivation runs whenever this is called (import and backfill).
 */
@Service
public class OfferMatchTermService {

    /** Derivation schema/algorithm version stamped on each refreshed offer, including zero-term derivations. */
    public static final int DERIVATION_VERSION = 1;

    private final OfferMatchRepository repository;
    private final BrandRepository brands;
    private final MfgFeatureProperties features;
    private final OfferMatchTermExtractor extractor = new OfferMatchTermExtractor();

    public OfferMatchTermService(OfferMatchRepository repository, BrandRepository brands, MfgFeatureProperties features) {
        this.repository = repository;
        this.brands = brands;
        this.features = features;
    }

    /** True when the nearby-business matching serving path is enabled; derivation itself ignores the flag. */
    public boolean matchingEnabled() {
        return features.nearbyBusinessMatchingEnabled();
    }

    public Mono<Void> refresh(Long offerId, Long merchantId, MatchDerivationInput input) {
        if (offerId == null) {
            return Mono.empty();
        }
        return brands
            .findAllAliases()
            .collectList()
            .flatMap(aliases -> {
                OfferDerivation derivation = extractor.extract(input, aliases);
                return repository
                    .replaceOfferBrands(offerId, derivation.brands())
                    .then(repository.replaceOfferMatchTerms(offerId, derivation.terms()))
                    .then(repository.markMatchDerived(offerId, DERIVATION_VERSION))
                    .then(
                        derivation.brandKey() == null || merchantId == null
                            ? Mono.<Void>empty()
                            : repository.updateMerchantBrandKey(merchantId, derivation.brandKey())
                    );
            });
    }
}
