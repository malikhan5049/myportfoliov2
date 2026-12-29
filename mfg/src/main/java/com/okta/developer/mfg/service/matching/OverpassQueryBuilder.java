package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.GeoBox;
import java.math.BigDecimal;

/**
 * Builds the Overpass QL query for named nearby businesses inside a {@link GeoBox}.
 *
 * <p>The query asks for JSON output with a hard 4 second server-side timeout, unions {@code nwr} (node, way and
 * relation) matches with a {@code name} tag for the supported location categories, and requests {@code center} so
 * ways and relations carry a representative point. The amenity selector is narrowed to the categories the mapper
 * understands; the other keys select every named value and let the mapper decide the taxonomy code.
 *
 * <p>Bounding-box values are emitted as {@code (south,west,north,east)} = {@code (minLat,minLon,maxLat,maxLon)}
 * and formatted locale-independently (always a '.' decimal separator).
 */
public final class OverpassQueryBuilder {

    public static final String QUERY_HEADER = "[out:json][timeout:4];";
    public static final String AMENITY_REGEX = "restaurant|cafe|fast_food|school|college|cinema|pharmacy|fuel";

    private OverpassQueryBuilder() {}

    /**
     * Builds the Overpass QL query text for the supplied bounding box.
     *
     * @param box the geographic bounding box; must not be {@code null}
     * @return Overpass QL query text
     */
    public static String build(GeoBox box) {
        if (box == null) {
            throw new IllegalArgumentException("box must not be null");
        }
        String bbox = bbox(box);
        StringBuilder ql = new StringBuilder();
        ql.append(QUERY_HEADER);
        ql.append("(\n");
        ql.append("nwr[\"name\"][\"shop\"]").append(bbox).append(";\n");
        ql.append("nwr[\"name\"][\"amenity\"~\"").append(AMENITY_REGEX).append("\"]").append(bbox).append(";\n");
        ql.append("nwr[\"name\"][\"office\"]").append(bbox).append(";\n");
        ql.append("nwr[\"name\"][\"leisure\"]").append(bbox).append(";\n");
        ql.append("nwr[\"name\"][\"craft\"]").append(bbox).append(";\n");
        ql.append(");\n");
        ql.append("out center tags;");
        return ql.toString();
    }

    private static String bbox(GeoBox box) {
        return (
            "(" +
            coordinate(box.minLat()) +
            "," +
            coordinate(box.minLon()) +
            "," +
            coordinate(box.maxLat()) +
            "," +
            coordinate(box.maxLon()) +
            ")"
        );
    }

    private static String coordinate(double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("geo box coordinates must be finite");
        }
        if (value == 0.0d) {
            return "0";
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
