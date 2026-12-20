package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.repository.BranchSpatialRepository;
import com.okta.developer.mfg.repository.NearbyQuery;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Runs one nearby search: the spatial query produces both groups, and this service assembles them into the response
 * together with the centre and radius the query was actually executed with.
 *
 * <p>{@code zip} rather than {@code concat}: the two group queries are independent, and {@code collectList} always
 * emits (an empty list when nothing matched), so the response is never silently empty on one side.
 */
@Service
public class OfferSearchService {

    private final BranchSpatialRepository spatial;
    private final OfferLifecycleProperties properties;

    public OfferSearchService(BranchSpatialRepository spatial, OfferLifecycleProperties properties) {
        this.spatial = spatial;
        this.properties = properties;
    }

    public Mono<NearbySearchResponse> search(NearbyQuery query) {
        return Mono.zip(
            spatial.findNearby(query, properties.freshnessTtlDays()).collectList(),
            spatial.findOnline(query, properties.freshnessTtlDays()).collectList(),
            (nearby, online) ->
                new NearbySearchResponse(nearby, online, query.latitude(), query.longitude(), query.radiusMetres())
        );
    }
}
