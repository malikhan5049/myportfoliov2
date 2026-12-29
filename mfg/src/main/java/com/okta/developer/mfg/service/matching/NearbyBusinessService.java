package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Nearby business lookup for business matching. Today it serves only internal branches (derived directly from
 * {@code branch}/{@code merchant}); the external Overpass provider and its cache are merged in by a later task,
 * which is why {@link NearbyProperties} is already a constructor dependency.
 *
 * <p>The lookup is advisory: a provider or database failure must never fail the caller's search, so errors are
 * replaced with an empty list. Results are ordered by {@code distanceMetres} ascending, with any distance-less row
 * last so ordering stays total.
 */
@Service
public class NearbyBusinessService {

    private static final Comparator<BusinessPlace> BY_DISTANCE = Comparator.comparing(
        BusinessPlace::distanceMetres,
        Comparator.nullsLast(Comparator.naturalOrder())
    );

    private final NearbyBusinessRepository repository;
    private final NearbyProperties properties;

    public NearbyBusinessService(NearbyBusinessRepository repository, NearbyProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /**
     * Returns the nearby business places within {@code radiusMetres}, nearest first. Always completes with a list:
     * an empty list when there are no places or when the lookup fails.
     */
    public Mono<List<BusinessPlace>> findWithin(double latitude, double longitude, int radiusMetres) {
        return Flux.defer(() -> repository.findInternalBranches(latitude, longitude, radiusMetres))
            .collectList()
            .map(places -> places.stream().sorted(BY_DISTANCE).toList())
            .onErrorResume(error -> Mono.just(List.of()));
    }
}
