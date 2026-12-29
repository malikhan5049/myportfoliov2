package com.okta.developer.mfg.service.taxonomy;

import com.okta.developer.mfg.repository.OfferTaxonomyView;
import com.okta.developer.mfg.repository.TaxonomyAssignment;
import com.okta.developer.mfg.repository.TaxonomyRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Coordinates taxonomy classification and persistence for offers. {@link #recompute} classifies the input with the
 * v1 classifier and replaces the offer's stored taxonomy rows and version in one write; {@link #clear} removes rows
 * and leaves {@code offer.taxonomy_version} null (used when the taxonomy feature flag is off).
 */
@Service
public class OfferTaxonomyService {

    private final TaxonomyRepository repository;
    private final OfferTaxonomyClassifier classifier;

    public OfferTaxonomyService(TaxonomyRepository repository, OfferTaxonomyClassifier classifier) {
        this.repository = repository;
        this.classifier = classifier;
    }

    /** Classifies {@code input} with {@code derivedBy} and replaces the offer's taxonomy rows at v1. */
    public Mono<Void> recompute(Long offerId, OfferTaxonomyClassifier.TaxonomyInput input, String derivedBy) {
        List<TaxonomyAssignment> assignments = classifier.classify(input, derivedBy);
        return repository.replaceOfferTerms(offerId, assignments, OfferTaxonomyClassifier.VERSION);
    }

    public Mono<Void> clear(Long offerId) {
        return repository.clearOfferTerms(offerId);
    }

    public Mono<OfferTaxonomyView> view(Long offerId) {
        return repository.findOfferTaxonomy(offerId);
    }

    public Mono<Map<Long, OfferTaxonomyView>> views(Collection<Long> offerIds) {
        return repository.findOfferTaxonomy(offerIds);
    }
}
