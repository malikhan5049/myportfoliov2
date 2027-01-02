package com.okta.developer.mfg.service.search.intent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.SearchIntentProperties;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.AppliedFilters;
import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.service.search.NearbySearchResponse;
import com.okta.developer.mfg.service.search.OfferSearchService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

class SearchIntentServiceTest {

    private final SearchIntentParser parser = new SearchIntentParser();

    @SuppressWarnings("unchecked")
    private ObjectProvider<SearchIntentModelHook> provider(SearchIntentModelHook hook) {
        ObjectProvider<SearchIntentModelHook> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(hook);
        return provider;
    }

    @Test
    void disabledHookIsNotCalled() {
        SearchIntentModelHook hook = mock(SearchIntentModelHook.class);
        SearchIntentService service = new SearchIntentService(parser, new SearchIntentProperties(false), provider(hook));
        String text = "coffee under 50 in Riyadh";

        SearchIntent result = service.parse(text).block();

        assertThat(result).isEqualTo(parser.parse(text));
        verify(hook, never()).refine(any(), any());
    }

    @Test
    void absentHookFallsBackToDeterministic() {
        SearchIntentService service = new SearchIntentService(parser, new SearchIntentProperties(true), provider(null));
        String text = "coffee in Riyadh";

        assertThat(service.parse(text).block()).isEqualTo(parser.parse(text));
    }

    @Test
    void enabledHookResultIsUsed() {
        SearchIntent refined = new SearchIntent(Set.of(OfferCategory.SHOPPING), "tea", 24.7, 46.6, 2000, null, null, "SA");
        SearchIntentModelHook hook = mock(SearchIntentModelHook.class);
        when(hook.refine(eq("coffee in Riyadh"), any(SearchIntent.class))).thenReturn(Mono.just(refined));
        SearchIntentService service = new SearchIntentService(parser, new SearchIntentProperties(true), provider(hook));

        assertThat(service.parse("coffee in Riyadh").block()).isEqualTo(refined);
    }

    @Test
    void emptyOrFailingHookFallsBackToDeterministic() {
        String text = "coffee in Riyadh";
        SearchIntent deterministic = parser.parse(text);
        SearchIntentModelHook emptyHook = mock(SearchIntentModelHook.class);
        when(emptyHook.refine(any(), any())).thenReturn(Mono.empty());
        SearchIntentService emptyService = new SearchIntentService(parser, new SearchIntentProperties(true), provider(emptyHook));
        assertThat(emptyService.parse(text).block()).isEqualTo(deterministic);

        SearchIntentModelHook failingHook = mock(SearchIntentModelHook.class);
        when(failingHook.refine(any(), any())).thenReturn(Mono.error(new RuntimeException("boom")));
        SearchIntentService failingService = new SearchIntentService(parser, new SearchIntentProperties(true), provider(failingHook));
        assertThat(failingService.parse(text).block()).isEqualTo(deterministic);
    }

    @Test
    void offerSearchIntentServicePrefersParsedLocationOverExplicit() {
        OfferSearchService searchService = mock(OfferSearchService.class);
        when(searchService.search(any(NearbyQuery.class))).thenReturn(Mono.just(stubResponse()));
        OfferSearchIntentService service = new OfferSearchIntentService(
            searchService,
            new SearchIntentService(parser, new SearchIntentProperties(false), provider(null))
        );

        OfferSearchIntentResponse response = service.search("coffee in Riyadh", 1.0, 2.0, 5000, 10, 2, null).block();

        ArgumentCaptor<NearbyQuery> captor = ArgumentCaptor.forClass(NearbyQuery.class);
        verify(searchService).search(captor.capture());
        NearbyQuery query = captor.getValue();
        assertThat(query.latitude()).isEqualTo(24.7136);
        assertThat(query.longitude()).isEqualTo(46.6753);
        assertThat(query.q()).isEqualTo("coffee");
        assertThat(query.categories()).contains(OfferCategory.DINING);
        assertThat(query.maxPrice()).isNull();
        assertThat(query.radiusMetres()).isEqualTo(5000);
        assertThat(query.limit()).isEqualTo(10);
        assertThat(query.offset()).isEqualTo(2);
        assertThat(query.countryCode()).isEqualTo("SA");

        assertThat(response.intent().latitude()).isEqualTo(24.7136);
        assertThat(response.intent().radiusMetres()).isEqualTo(5000);
        assertThat(response.results()).isNotNull();
    }

    @Test
    void offerSearchIntentServiceUsesExplicitContextAndDefaults() {
        OfferSearchService searchService = mock(OfferSearchService.class);
        when(searchService.search(any(NearbyQuery.class))).thenReturn(Mono.just(stubResponse()));
        OfferSearchIntentService service = new OfferSearchIntentService(
            searchService,
            new SearchIntentService(parser, new SearchIntentProperties(false), provider(null))
        );

        service.search("coffee", 24.0, 46.0, null, null, null, "sa").block();

        ArgumentCaptor<NearbyQuery> captor = ArgumentCaptor.forClass(NearbyQuery.class);
        verify(searchService).search(captor.capture());
        NearbyQuery query = captor.getValue();
        assertThat(query.latitude()).isEqualTo(24.0);
        assertThat(query.longitude()).isEqualTo(46.0);
        assertThat(query.radiusMetres()).isEqualTo(10000);
        assertThat(query.limit()).isEqualTo(20);
        assertThat(query.offset()).isEqualTo(0);
    }

    @Test
    void offerSearchIntentServiceRequiresLocation() {
        OfferSearchService searchService = mock(OfferSearchService.class);
        OfferSearchIntentService service = new OfferSearchIntentService(
            searchService,
            new SearchIntentService(parser, new SearchIntentProperties(false), provider(null))
        );

        assertThatThrownBy(() -> service.search("coffee", null, null, null, null, null, null).block())
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("location_required");
        verify(searchService, never()).search(any());
    }

    @Test
    void offerSearchIntentServiceMapsBudgetThrough() {
        OfferSearchService searchService = mock(OfferSearchService.class);
        when(searchService.search(any(NearbyQuery.class))).thenReturn(Mono.just(stubResponse()));
        OfferSearchIntentService service = new OfferSearchIntentService(
            searchService,
            new SearchIntentService(parser, new SearchIntentProperties(false), provider(null))
        );

        service.search("coffee under 50 in Riyadh", null, null, null, null, null, null).block();

        ArgumentCaptor<NearbyQuery> captor = ArgumentCaptor.forClass(NearbyQuery.class);
        verify(searchService).search(captor.capture());
        assertThat(captor.getValue().maxPrice()).isEqualByComparingTo("50");
        assertThat(captor.getValue().minPrice()).isNull();
    }

    private static NearbySearchResponse stubResponse() {
        return new NearbySearchResponse(
            List.of(),
            List.of(),
            List.of(),
            24.7136,
            46.6753,
            5000,
            3,
            0,
            false,
            0,
            true,
            "SA",
            0,
            new AppliedFilters(List.of(), List.of(), List.of(), List.of()),
            new FacetCounts(List.of(), List.of())
        );
    }
}
