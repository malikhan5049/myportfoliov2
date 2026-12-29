package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

class NearbyBusinessServiceTest {

    private static final double LAT = 24.7136;
    private static final double LON = 46.6753;

    private static BusinessPlace internalPlace(long branchId, double distanceMetres) {
        return new BusinessPlace(
            null,
            branchId,
            null,
            null,
            "Merchant " + branchId,
            null,
            "merchant " + branchId,
            null,
            null,
            null,
            "Address " + branchId,
            null,
            LAT,
            LON,
            "INTERNAL",
            distanceMetres
        );
    }

    private static NearbyBusinessService service(NearbyBusinessRepository repository) {
        return new NearbyBusinessService(repository, new NearbyProperties(15000, null));
    }

    @Test
    void returns_sorted_internal_places_and_never_propagates_provider_errors() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        when(repository.findInternalBranches(LAT, LON, 5_000)).thenReturn(
            Flux.just(internalPlace(2L, 820.5), internalPlace(1L, 120.25), internalPlace(3L, 2_400.0))
        );
        when(repository.findInternalBranches(LAT, LON, 6_000)).thenReturn(Flux.error(new IllegalStateException("provider unavailable")));
        NearbyBusinessService service = service(repository);

        List<BusinessPlace> sorted = service.findWithin(LAT, LON, 5_000).block();

        assertThat(sorted).extracting(BusinessPlace::branchId).containsExactly(1L, 2L, 3L);
        assertThat(sorted).extracting(BusinessPlace::distanceMetres).containsExactly(120.25, 820.5, 2_400.0);
        assertThat(sorted).allSatisfy(place -> assertThat(place.source()).isEqualTo("INTERNAL"));

        List<BusinessPlace> onError = service.findWithin(LAT, LON, 6_000).block();

        assertThat(onError).isNotNull().isEmpty();
        verify(repository).findInternalBranches(LAT, LON, 6_000);
    }

    @Test
    void emits_empty_list_when_no_internal_places_are_found() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        when(repository.findInternalBranches(LAT, LON, 1_000)).thenReturn(Flux.empty());

        List<BusinessPlace> places = service(repository).findWithin(LAT, LON, 1_000).block();

        assertThat(places).isNotNull().isEmpty();
    }
}
