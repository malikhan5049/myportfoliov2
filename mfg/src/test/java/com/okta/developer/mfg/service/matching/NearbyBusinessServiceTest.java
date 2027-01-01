package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.NearbyProperties;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.NearbyBusinessRepository;
import com.okta.developer.mfg.util.BrandNormalizer;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class NearbyBusinessServiceTest {

    private static final double LAT = 24.7136;
    private static final double LON = 46.6753;

    private static BusinessPlace internalPlace(long branchId, double distanceMetres) {
        return internalPlace(branchId, "Merchant " + branchId, null, LAT, LON, distanceMetres);
    }

    private static BusinessPlace internalPlace(
        long branchId,
        String name,
        String brandKey,
        double latitude,
        double longitude,
        double distanceMetres
    ) {
        return new BusinessPlace(
            null,
            branchId,
            null,
            null,
            name,
            null,
            BrandNormalizer.normalize(name),
            brandKey,
            null,
            null,
            "Address " + branchId,
            null,
            latitude,
            longitude,
            "INTERNAL",
            distanceMetres
        );
    }

    private static BusinessPlace osmPlace(String name, String brandKey, double latitude, double longitude) {
        return new BusinessPlace(
            null,
            null,
            "N",
            9001L,
            name,
            null,
            BrandNormalizer.normalize(name),
            brandKey,
            "food_drink.grocery",
            "example.test",
            "Somewhere",
            null,
            latitude,
            longitude,
            "OSM",
            null
        );
    }

    private static NearbyProperties overpassProperties(boolean enabled) {
        return new NearbyProperties(
            15000,
            new NearbyProperties.OverpassProperties(
                enabled,
                NearbyProperties.DEFAULT_OVERPASS_URL,
                24,
                7,
                4000,
                1,
                2000L,
                120
            )
        );
    }

    private static NearbyBusinessService service(NearbyBusinessRepository repository) {
        return new NearbyBusinessService(repository, new NearbyProperties(15000, null), mock(OverpassPlaceService.class));
    }

    @Test
    void returns_sorted_internal_places_and_never_propagates_provider_errors() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        OverpassPlaceService overpassPlaceService = mock(OverpassPlaceService.class);
        when(repository.findInternalBranches(LAT, LON, 5_000)).thenReturn(
            Flux.just(internalPlace(2L, 820.5), internalPlace(1L, 120.25), internalPlace(3L, 2_400.0))
        );
        when(repository.findInternalBranches(LAT, LON, 6_000)).thenReturn(Flux.error(new IllegalStateException("provider unavailable")));
        NearbyBusinessService service = new NearbyBusinessService(
            repository,
            new NearbyProperties(15000, null),
            overpassPlaceService
        );

        List<BusinessPlace> sorted = service.findWithin(LAT, LON, 5_000).block();

        assertThat(sorted).extracting(BusinessPlace::branchId).containsExactly(1L, 2L, 3L);
        assertThat(sorted).extracting(BusinessPlace::distanceMetres).containsExactly(120.25, 820.5, 2_400.0);
        assertThat(sorted).allSatisfy(place -> assertThat(place.source()).isEqualTo("INTERNAL"));

        List<BusinessPlace> onError = service.findWithin(LAT, LON, 6_000).block();

        assertThat(onError).isNotNull().isEmpty();
        verify(repository).findInternalBranches(LAT, LON, 6_000);
        verifyNoInteractions(overpassPlaceService);
    }

    @Test
    void findWithinLocalBranches_returns_sorted_internal_places_and_never_calls_overpass() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        OverpassPlaceService overpassPlaceService = mock(OverpassPlaceService.class);
        when(repository.findInternalBranches(LAT, LON, 5_000)).thenReturn(
            Flux.just(internalPlace(2L, 820.5), internalPlace(1L, 20.0))
        );
        NearbyBusinessService service = new NearbyBusinessService(
            repository,
            overpassProperties(true),
            overpassPlaceService
        );

        List<BusinessPlace> places = service.findWithinLocalBranches(LAT, LON, 5_000).block();

        assertThat(places).extracting(BusinessPlace::branchId).containsExactly(1L, 2L);
        assertThat(places).extracting(BusinessPlace::source).containsOnly("INTERNAL");
        verify(repository).findInternalBranches(LAT, LON, 5_000);
        verifyNoInteractions(overpassPlaceService);
    }

    @Test
    void emits_empty_list_when_no_internal_places_are_found() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        when(repository.findInternalBranches(LAT, LON, 1_000)).thenReturn(Flux.empty());

        List<BusinessPlace> places = service(repository).findWithin(LAT, LON, 1_000).block();

        assertThat(places).isNotNull().isEmpty();
    }

    @Test
    void prefers_internal_branch_over_equivalent_osm_place_within_150m() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        OverpassPlaceService overpassPlaceService = mock(OverpassPlaceService.class);
        BusinessPlace internal = internalPlace(7L, "LuLu", "lulu", LAT, LON, 20.0);
        BusinessPlace osm = osmPlace("LuLu", "lulu", LAT + 0.00045, LON);
        when(repository.findInternalBranches(LAT, LON, 5_000)).thenReturn(Flux.just(internal));
        when(overpassPlaceService.findPlaces(LAT, LON, 5_000)).thenReturn(Mono.just(List.of(osm)));
        NearbyBusinessService service = new NearbyBusinessService(repository, overpassProperties(true), overpassPlaceService);

        List<BusinessPlace> places = service.findWithin(LAT, LON, 5_000).block();

        assertThat(places).hasSize(1);
        assertThat(places.get(0).source()).isEqualTo("INTERNAL");
        assertThat(places.get(0).branchId()).isEqualTo(7L);
    }

    @Test
    void keeps_dissimilar_osm_place() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        OverpassPlaceService overpassPlaceService = mock(OverpassPlaceService.class);
        BusinessPlace internal = internalPlace(7L, "LuLu", "lulu", LAT, LON, 30.0);
        BusinessPlace osm = osmPlace("Other Cafe", null, LAT + 0.0018, LON);
        when(repository.findInternalBranches(LAT, LON, 5_000)).thenReturn(Flux.just(internal));
        when(overpassPlaceService.findPlaces(LAT, LON, 5_000)).thenReturn(Mono.just(List.of(osm)));
        NearbyBusinessService service = new NearbyBusinessService(repository, overpassProperties(true), overpassPlaceService);

        List<BusinessPlace> places = service.findWithin(LAT, LON, 5_000).block();

        assertThat(places).hasSize(2);
        assertThat(places.get(0).source()).isEqualTo("INTERNAL");
        assertThat(places.get(0).distanceMetres()).isEqualTo(30.0);
        assertThat(places.get(1).source()).isEqualTo("OSM");
        assertThat(places.get(1).nameEn()).isEqualTo("Other Cafe");
        assertThat(places.get(1).distanceMetres()).isBetween(190.0, 210.0);
    }

    @Test
    void keeps_equivalent_osm_place_beyond_150m() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        OverpassPlaceService overpassPlaceService = mock(OverpassPlaceService.class);
        BusinessPlace internal = internalPlace(7L, "LuLu", "lulu", LAT, LON, 30.0);
        BusinessPlace osm = osmPlace("LuLu", "lulu", LAT + 0.0030, LON);
        when(repository.findInternalBranches(LAT, LON, 5_000)).thenReturn(Flux.just(internal));
        when(overpassPlaceService.findPlaces(LAT, LON, 5_000)).thenReturn(Mono.just(List.of(osm)));
        NearbyBusinessService service = new NearbyBusinessService(repository, overpassProperties(true), overpassPlaceService);

        List<BusinessPlace> places = service.findWithin(LAT, LON, 5_000).block();

        assertThat(places).hasSize(2);
        assertThat(places).extracting(BusinessPlace::source).containsExactly("INTERNAL", "OSM");
        assertThat(places.get(1).distanceMetres()).isBetween(320.0, 350.0);
    }

    @Test
    void overpass_exception_returns_internal_branches_only() {
        NearbyBusinessRepository repository = mock(NearbyBusinessRepository.class);
        OverpassPlaceService overpassPlaceService = mock(OverpassPlaceService.class);
        BusinessPlace internal = internalPlace(7L, "LuLu", "lulu", LAT, LON, 20.0);
        when(repository.findInternalBranches(LAT, LON, 5_000)).thenReturn(Flux.just(internal));
        when(overpassPlaceService.findPlaces(LAT, LON, 5_000)).thenReturn(Mono.error(new IllegalStateException("overpass down")));
        NearbyBusinessService service = new NearbyBusinessService(repository, overpassProperties(true), overpassPlaceService);

        List<BusinessPlace> places = service.findWithin(LAT, LON, 5_000).block();

        assertThat(places).hasSize(1);
        assertThat(places.get(0).source()).isEqualTo("INTERNAL");
        assertThat(places.get(0).branchId()).isEqualTo(7L);
    }
}
