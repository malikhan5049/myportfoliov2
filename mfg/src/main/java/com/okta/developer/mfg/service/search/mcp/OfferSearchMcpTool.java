package com.okta.developer.mfg.service.search.mcp;

import com.okta.developer.mfg.service.search.intent.OfferSearchIntentResponse;
import com.okta.developer.mfg.service.search.intent.OfferSearchIntentService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/**
 * MCP tool {@code search_offers}: maps a natural-language offer search phrase (English or Arabic) to categories,
 * keywords, location, radius and budget and runs the existing nearby offer search.
 */
@Component
public class OfferSearchMcpTool {

    public static final String NAME = "search_offers";

    private final OfferSearchIntentService searchIntentService;

    public OfferSearchMcpTool(OfferSearchIntentService searchIntentService) {
        this.searchIntentService = searchIntentService;
    }

    public String name() {
        return NAME;
    }

    public Map<String, Object> definition() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("query", Map.of("type", "string", "description", "Natural-language offer search phrase"));
        properties.put("lat", Map.of("type", "number", "description", "Optional latitude when the phrase has no location"));
        properties.put("lon", Map.of("type", "number", "description", "Optional longitude when the phrase has no location"));
        properties.put("radius", Map.of("type", "integer", "description", "Optional search radius in metres"));
        properties.put("limit", Map.of("type", "integer", "description", "Optional result limit"));
        properties.put("offset", Map.of("type", "integer", "description", "Optional result offset"));

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.of("query"));

        Map<String, Object> definition = new LinkedHashMap<>();
        definition.put("name", NAME);
        definition.put(
            "description",
            "Search nearby offers using natural language in English or Arabic. " +
                "Maps category, keywords, location, radius and budget (e.g. 'coffee under 50 in Riyadh')."
        );
        definition.put("inputSchema", schema);
        return definition;
    }

    public Mono<Map<String, Object>> call(Map<String, Object> arguments) {
        Map<String, Object> args = arguments == null ? Map.of() : arguments;
        String query;
        Double lat;
        Double lon;
        Integer radius;
        Integer limit;
        Integer offset;
        try {
            query = stringArg(args, "query");
            lat = doubleArg(args, "lat");
            lon = doubleArg(args, "lon");
            radius = intArg(args, "radius");
            limit = intArg(args, "limit");
            offset = intArg(args, "offset");
        } catch (IllegalArgumentException ex) {
            return Mono.just(errorResult(ex.getMessage()));
        }
        if (query == null || query.isBlank()) {
            return Mono.just(errorResult("query_required"));
        }
        return searchIntentService
            .search(query, lat, lon, radius, limit, offset, null)
            .map(this::successResult)
            .onErrorResume(error -> Mono.just(errorResult(errorMessage(error))));
    }

    private Map<String, Object> successResult(OfferSearchIntentResponse response) {
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("query", response.query());
        structured.put("intent", response.intent());
        structured.put("results", response.results());

        String summary =
            "Found " + (response.results() == null ? 0 : response.results().total()) + " offers for query: " + response.query();
        return toolResult(summary, structured, false);
    }

    private static Map<String, Object> errorResult(String message) {
        return toolResult(message == null || message.isBlank() ? "search_failed" : message, null, true);
    }

    private static Map<String, Object> toolResult(String text, Map<String, Object> structured, boolean isError) {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("type", "text");
        content.put("text", text);

        List<Map<String, Object>> contentList = new ArrayList<>();
        contentList.add(content);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", contentList);
        if (structured != null) {
            result.put("structuredContent", structured);
        }
        result.put("isError", isError);
        return result;
    }

    private static String errorMessage(Throwable error) {
        if (error instanceof ResponseStatusException status && status.getReason() != null) {
            return status.getReason();
        }
        return error.getMessage() == null ? "search_failed" : error.getMessage();
    }

    private static String stringArg(Map<String, Object> args, String key) {
        Object value = args.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            return text;
        }
        throw new IllegalArgumentException(key + " must be a string");
    }

    private static Double doubleArg(Map<String, Object> args, String key) {
        Object value = args.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(key + " must be a number");
            }
        }
        throw new IllegalArgumentException(key + " must be a number");
    }

    private static Integer intArg(Map<String, Object> args, String key) {
        Object value = args.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(key + " must be an integer");
            }
        }
        throw new IllegalArgumentException(key + " must be an integer");
    }
}
