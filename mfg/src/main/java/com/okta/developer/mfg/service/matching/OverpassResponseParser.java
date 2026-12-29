package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.OsmPlaceRow;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Parses an Overpass JSON response ({@code out center tags;}) into raw {@link OsmPlaceRow} records.
 *
 * <p>Nodes carry geometry on {@code lat}/{@code lon}; ways and relations must carry {@code center.lat}/
 * {@code center.lon}. Only elements of type {@code node}, {@code way} or {@code relation} with a numeric id, a
 * non-blank {@code tags.name} and numeric geometry are returned; any record missing those required fields, an
 * unknown element type, or a non-object shape is skipped without failing the whole response. A body that is not a
 * JSON object with an {@code elements} array throws {@link OverpassResponseException}, which callers treat as a
 * provider failure.
 *
 * <p>Extracted fields: {@code name}, {@code name:en}, {@code name:ar}, {@code website} (falling back to
 * {@code contact:website}), {@code addr:full} (falling back to the non-blank parts of {@code addr:street},
 * {@code addr:housenumber} and {@code addr:city}), and the taxonomy v1 category code from
 * {@link OsmCategoryMapper#toTaxonomyCode(Map)}.
 */
@Component
public class OverpassResponseParser {

    private static final Logger LOG = LoggerFactory.getLogger(OverpassResponseParser.class);
    private static final List<String> CATEGORY_KEYS = List.of("shop", "amenity", "office", "leisure", "craft");

    private final ObjectMapper mapper;

    public OverpassResponseParser(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * Parses the supplied Overpass JSON body.
     *
     * @param body raw response body
     * @return valid places in response order; never {@code null}
     * @throws OverpassResponseException when the body is blank, not JSON, or lacks an {@code elements} array
     */
    public List<OsmPlaceRow> parse(String body) {
        if (body == null || body.isBlank()) {
            throw new OverpassResponseException("Overpass response body is empty");
        }
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (RuntimeException e) {
            throw new OverpassResponseException("Overpass response is not valid JSON", e);
        }
        if (root == null || !root.isObject()) {
            throw new OverpassResponseException("Overpass response is not a JSON object");
        }
        JsonNode elements = root.get("elements");
        if (elements == null || !elements.isArray()) {
            throw new OverpassResponseException("Overpass response is missing the elements array");
        }
        List<OsmPlaceRow> places = new ArrayList<>();
        for (JsonNode element : elements) {
            OsmPlaceRow place = parseElement(element);
            if (place != null) {
                places.add(place);
            } else {
                LOG.debug("skipping malformed Overpass element");
            }
        }
        return places;
    }

    private OsmPlaceRow parseElement(JsonNode element) {
        if (element == null || !element.isObject()) {
            return null;
        }
        String type = textOrNull(element.get("type"));
        if (type == null) {
            return null;
        }
        String osmType = switch (type) {
            case "node" -> "N";
            case "way" -> "W";
            case "relation" -> "R";
            default -> null;
        };
        if (osmType == null) {
            return null;
        }
        JsonNode idNode = element.get("id");
        if (idNode == null || idNode.isNull() || !idNode.isNumber()) {
            return null;
        }
        long osmId = idNode.longValue();
        JsonNode tags = element.get("tags");
        if (tags == null || !tags.isObject()) {
            return null;
        }
        String name = textOrNull(tags.get("name"));
        if (name == null) {
            return null;
        }
        double latitude;
        double longitude;
        if ("N".equals(osmType)) {
            JsonNode latNode = element.get("lat");
            JsonNode lonNode = element.get("lon");
            if (latNode == null || lonNode == null || !latNode.isNumber() || !lonNode.isNumber()) {
                return null;
            }
            latitude = latNode.doubleValue();
            longitude = lonNode.doubleValue();
        } else {
            JsonNode center = element.get("center");
            if (center == null || !center.isObject()) {
                return null;
            }
            JsonNode latNode = center.get("lat");
            JsonNode lonNode = center.get("lon");
            if (latNode == null || lonNode == null || !latNode.isNumber() || !lonNode.isNumber()) {
                return null;
            }
            latitude = latNode.doubleValue();
            longitude = lonNode.doubleValue();
        }
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) {
            return null;
        }
        String nameEn = textOrNull(tags.get("name:en"));
        String nameAr = textOrNull(tags.get("name:ar"));
        String website = firstNonBlank(textOrNull(tags.get("website")), textOrNull(tags.get("contact:website")));
        String addressText = address(tags);
        String categoryCode = OsmCategoryMapper.toTaxonomyCode(categoryTags(tags));
        return new OsmPlaceRow(osmType, osmId, name, nameEn, nameAr, website, addressText, categoryCode, latitude, longitude);
    }

    private static Map<String, String> categoryTags(JsonNode tags) {
        Map<String, String> map = new HashMap<>();
        for (String key : CATEGORY_KEYS) {
            String value = textOrNull(tags.get(key));
            if (value != null) {
                map.put(key, value);
            }
        }
        return map;
    }

    private static String address(JsonNode tags) {
        String full = textOrNull(tags.get("addr:full"));
        if (full != null) {
            return full;
        }
        String street = textOrNull(tags.get("addr:street"));
        String housenumber = textOrNull(tags.get("addr:housenumber"));
        String city = textOrNull(tags.get("addr:city"));
        String line1;
        if (street != null && housenumber != null) {
            line1 = street + " " + housenumber;
        } else if (street != null) {
            line1 = street;
        } else {
            line1 = housenumber;
        }
        if (line1 == null) {
            return city;
        }
        return city == null ? line1 : line1 + ", " + city;
    }

    private static String firstNonBlank(String first, String second) {
        return first != null ? first : second;
    }

    private static String textOrNull(JsonNode node) {
        if (node == null || node.isNull() || node.isObject() || node.isArray()) {
            return null;
        }
        try {
            String value = node.asString();
            if (value == null) {
                return null;
            }
            String trimmed = value.trim();
            return trimmed.isEmpty() ? null : trimmed;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
