package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.CityBoundaryRepository;
import com.okta.developer.mfg.service.importer.CityRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Loads the bundled coarse city boundary placeholders from {@code reference/city-boundaries.geojson} FeatureCollection.
 * The bundled rectangles approximate city extents for initial development and are NOT OSM-derived; they are labelled
 * with {@code source = "BUNDLED_PLACEHOLDER"} and must be replaced with real OSM administrative polygons (ODbL
 * attribution) before production. Features whose {@code properties.city_key} is not a known {@link CityRegistry} city
 * or whose geometry is not a Polygon/MultiPolygon are skipped; single Polygons are wrapped as MultiPolygons before upsert.
 */
@Service
public class CityBoundaryLoader {

    private static final Logger LOG = LoggerFactory.getLogger(CityBoundaryLoader.class);
    private static final String BUNDLED_RESOURCE = "/reference/city-boundaries.geojson";
    private static final String SOURCE = "BUNDLED_PLACEHOLDER";

    private final CityBoundaryRepository boundaries;
    private final CityRegistry cities;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final String resourcePath;

    @Autowired
    public CityBoundaryLoader(CityBoundaryRepository boundaries, CityRegistry cities, ObjectMapper mapper, Clock clock) {
        this(boundaries, cities, mapper, clock, BUNDLED_RESOURCE);
    }

    public CityBoundaryLoader(
        CityBoundaryRepository boundaries,
        CityRegistry cities,
        ObjectMapper mapper,
        Clock clock,
        String resourcePath
    ) {
        this.boundaries = boundaries;
        this.cities = cities;
        this.mapper = mapper;
        this.clock = clock;
        this.resourcePath = resourcePath;
    }

    /** Upserts every valid bundled feature and returns the number of boundaries written; a missing resource yields 0. */
    public Mono<Integer> loadBundled() {
        return Mono
            .fromCallable(this::readFeatures)
            .flatMap(features -> {
                if (features.isEmpty()) {
                    return Mono.just(0);
                }
                Instant fetchedAt = Instant.now(clock);
                return Flux
                    .fromIterable(features)
                    .concatMap(feature ->
                        boundaries.upsertBoundary(feature.cityKey(), feature.geometryJson(), SOURCE, fetchedAt).thenReturn(1)
                    )
                    .reduce(0, Integer::sum);
            });
    }

    private List<Feature> readFeatures() {
        InputStream stream = CityBoundaryLoader.class.getResourceAsStream(resourcePath);
        if (stream == null) {
            LOG.debug("city boundary resource {} is not on the classpath", resourcePath);
            return List.of();
        }
        try (InputStream in = stream) {
            JsonNode root = mapper.readTree(in);
            if (root == null || !root.isObject()) {
                return List.of();
            }
            JsonNode featuresNode = root.get("features");
            if (featuresNode == null || !featuresNode.isArray()) {
                return List.of();
            }
            List<Feature> features = new ArrayList<>();
            for (JsonNode feature : featuresNode) {
                Feature parsed = parseFeature(feature);
                if (parsed == null) {
                    LOG.debug("skipping malformed or unknown-city boundary feature");
                } else {
                    features.add(parsed);
                }
            }
            return features;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read classpath resource " + resourcePath, e);
        }
    }

    private Feature parseFeature(JsonNode feature) {
        if (feature == null || !feature.isObject()) {
            return null;
        }
        JsonNode properties = feature.get("properties");
        JsonNode geometry = feature.get("geometry");
        if (properties == null || !properties.isObject() || geometry == null || !geometry.isObject()) {
            return null;
        }
        JsonNode cityNode = properties.get("city_key");
        if (cityNode == null || cityNode.isNull()) {
            return null;
        }
        String cityKey = cityNode.asString();
        if (cityKey == null || cityKey.isBlank() || cities.byKey(cityKey.trim()).isEmpty()) {
            return null;
        }
        cityKey = cityKey.trim();
        JsonNode typeNode = geometry.get("type");
        JsonNode coordinatesNode = geometry.get("coordinates");
        if (typeNode == null || typeNode.isNull() || coordinatesNode == null || !coordinatesNode.isArray()) {
            return null;
        }
        String type = typeNode.asString();
        if (coordinatesNode.size() == 0) {
            return null;
        }
        try {
            if ("MultiPolygon".equals(type)) {
                return new Feature(cityKey, mapper.writeValueAsString(geometry));
            }
            if ("Polygon".equals(type)) {
                ObjectNode multi = mapper.createObjectNode();
                multi.put("type", "MultiPolygon");
                ArrayNode coordinates = multi.putArray("coordinates");
                coordinates.add(coordinatesNode);
                return new Feature(cityKey, mapper.writeValueAsString(multi));
            }
        } catch (RuntimeException e) {
            LOG.debug("skipping boundary feature for {} with invalid geometry", cityKey, e);
            return null;
        }
        return null;
    }

    private record Feature(String cityKey, String geometryJson) {}
}
