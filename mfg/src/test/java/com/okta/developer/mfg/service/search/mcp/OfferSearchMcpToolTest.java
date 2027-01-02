package com.okta.developer.mfg.service.search.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.mfg.config.SearchIntentProperties;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.repository.AppliedFilters;
import com.okta.developer.mfg.repository.FacetCounts;
import com.okta.developer.mfg.repository.NearbyQuery;
import com.okta.developer.mfg.service.search.NearbySearchResponse;
import com.okta.developer.mfg.service.search.OfferSearchService;
import com.okta.developer.mfg.service.search.intent.OfferSearchIntentService;
import com.okta.developer.mfg.service.search.intent.SearchIntentModelHook;
import com.okta.developer.mfg.service.search.intent.SearchIntentParser;
import com.okta.developer.mfg.service.search.intent.SearchIntentService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import reactor.core.publisher.Mono;

class OfferSearchMcpToolTest {

    private OfferSearchService searchService;
    private OfferSearchMcpTool tool;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        searchService = mock(OfferSearchService.class);
        when(searchService.search(any(NearbyQuery.class))).thenReturn(Mono.just(stubResponse()));
        ObjectProvider<SearchIntentModelHook> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        SearchIntentService intentService = new SearchIntentService(new SearchIntentParser(), new SearchIntentProperties(false), provider);
        tool = new OfferSearchMcpTool(new OfferSearchIntentService(searchService, intentService));
    }

    @Test
    @SuppressWarnings("unchecked")
    void mapsNaturalLanguageArgumentsAndReturnsStructuredResult() {
        Map<String, Object> result = tool.call(Map.of("query", "coffee under 50 in Riyadh", "radius", 3000, "limit", 5)).block();

        ArgumentCaptor<NearbyQuery> captor = ArgumentCaptor.forClass(NearbyQuery.class);
        verify(searchService).search(captor.capture());
        NearbyQuery query = captor.getValue();
        assertThat(query.q()).isEqualTo("coffee");
        assertThat(query.categories()).contains(OfferCategory.DINING);
        assertThat(query.latitude()).isEqualTo(24.7136);
        assertThat(query.longitude()).isEqualTo(46.6753);
        assertThat(query.radiusMetres()).isEqualTo(3000);
        assertThat(query.limit()).isEqualTo(5);
        assertThat(query.maxPrice()).isEqualByComparingTo("50");
        assertThat(query.minPrice()).isNull();
        assertThat(query.countryCode()).isEqualTo("SA");

        assertThat(result.get("isError")).isEqualTo(false);
        Map<String, Object> structured = (Map<String, Object>) result.get("structuredContent");
        assertThat(structured).containsKeys("query", "intent", "results");
        assertThat(structured.get("query")).isEqualTo("coffee under 50 in Riyadh");
        List<?> content = (List<?>) result.get("content");
        assertThat(content).hasSize(1);
        Map<?, ?> textItem = (Map<?, ?>) content.get(0);
        assertThat(textItem.get("type")).isEqualTo("text");
        assertThat((String) textItem.get("text")).contains("Found 3 offers");
    }

    @Test
    void missingQueryIsToolError() {
        Map<String, Object> result = tool.call(Map.of()).block();

        assertThat(result.get("isError")).isEqualTo(true);
        Map<?, ?> content = (Map<?, ?>) ((List<?>) result.get("content")).get(0);
        assertThat(content.get("text")).isEqualTo("query_required");
    }

    @Test
    void missingLocationIsToolError() {
        Map<String, Object> result = tool.call(Map.of("query", "coffee")).block();

        assertThat(result.get("isError")).isEqualTo(true);
        Map<?, ?> content = (Map<?, ?>) ((List<?>) result.get("content")).get(0);
        assertThat(content.get("text")).isEqualTo("location_required");
    }

    @Test
    void invalidArgumentTypeIsToolError() {
        Map<String, Object> result = tool.call(Map.of("query", "coffee", "lat", "not-a-number")).block();

        assertThat(result.get("isError")).isEqualTo(true);
        Map<?, ?> content = (Map<?, ?>) ((List<?>) result.get("content")).get(0);
        assertThat((String) content.get("text")).contains("lat");
    }

    private static NearbySearchResponse stubResponse() {
        return new NearbySearchResponse(
            List.of(),
            List.of(),
            List.of(),
            24.7136,
            46.6753,
            3000,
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
