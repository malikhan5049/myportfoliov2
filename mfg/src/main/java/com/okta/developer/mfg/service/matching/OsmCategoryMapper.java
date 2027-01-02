package com.okta.developer.mfg.service.matching;

import java.util.Locale;
import java.util.Map;

/**
 * Maps OpenStreetMap place tags to taxonomy v1 {@code DOMAIN} codes for the nearby-business overlay.
 *
 * <p>The tag keys are inspected in a fixed priority order: {@code shop}, then {@code amenity}, then {@code office},
 * then {@code leisure}, then {@code craft}. The first mapped value wins, so a place carrying both a shop and an
 * amenity tag is classified by its shop. {@code craft} has no per-value table: any craft maps to
 * {@code home_services.maintenance}. A tag key with an unmapped value does not stop the scan; when no key maps, the
 * result is {@code other.general}. Unmapped values deliberately fall back to {@code other.general} rather than a
 * guessed parent domain, so an unknown OSM value is never presented as a confident category.
 *
 * <p>Exact mapping table (values are compared after trimming and lower-casing with {@link Locale#ROOT}):
 * <pre>
 * shop=supermarket       -&gt; food_drink.grocery
 * shop=convenience       -&gt; food_drink.grocery
 * shop=bakery            -&gt; food_drink.bakery
 * shop=electronics       -&gt; shopping.electronics
 * shop=mobile_phone      -&gt; shopping.electronics
 * shop=clothes           -&gt; shopping.fashion
 * shop=mall              -&gt; shopping.general
 * shop=department_store  -&gt; shopping.general
 * shop=furniture         -&gt; shopping.home_goods
 * shop=toys              -&gt; shopping.kids_products
 * shop=car_repair        -&gt; automotive.maintenance
 * shop=car               -&gt; automotive.car_deals
 * shop=travel_agency     -&gt; travel.general
 * amenity=restaurant     -&gt; food_drink.dining
 * amenity=fast_food      -&gt; food_drink.dining
 * amenity=cafe           -&gt; food_drink.cafe
 * amenity=fuel           -&gt; automotive.fuel
 * amenity=school         -&gt; education_family.schools
 * amenity=college        -&gt; education_family.classes
 * amenity=pharmacy       -&gt; health_beauty.pharmacy
 * amenity=cinema         -&gt; entertainment.cinema
 * office=bank            -&gt; finance.banking
 * office=telecom         -&gt; telecom.general
 * leisure=fitness_centre -&gt; health_beauty.fitness
 * craft=*                -&gt; home_services.maintenance
 * </pre>
 */
public final class OsmCategoryMapper {

    public static final String FALLBACK_CODE = "other.general";
    public static final String CRAFT_CODE = "home_services.maintenance";

    private static final String KEY_SHOP = "shop";
    private static final String KEY_AMENITY = "amenity";
    private static final String KEY_OFFICE = "office";
    private static final String KEY_LEISURE = "leisure";
    private static final String KEY_CRAFT = "craft";

    private static final String[] KEY_PRIORITY = { KEY_SHOP, KEY_AMENITY, KEY_OFFICE, KEY_LEISURE, KEY_CRAFT };

    private static final Map<String, Map<String, String>> MAPPINGS = Map.of(
        KEY_SHOP,
        Map.ofEntries(
            Map.entry("supermarket", "food_drink.grocery"),
            Map.entry("convenience", "food_drink.grocery"),
            Map.entry("bakery", "food_drink.bakery"),
            Map.entry("electronics", "shopping.electronics"),
            Map.entry("mobile_phone", "shopping.electronics"),
            Map.entry("clothes", "shopping.fashion"),
            Map.entry("mall", "shopping.general"),
            Map.entry("department_store", "shopping.general"),
            Map.entry("furniture", "shopping.home_goods"),
            Map.entry("toys", "shopping.kids_products"),
            Map.entry("car_repair", "automotive.maintenance"),
            Map.entry("car", "automotive.car_deals"),
            Map.entry("travel_agency", "travel.general")
        ),
        KEY_AMENITY,
        Map.of(
            "restaurant",
            "food_drink.dining",
            "fast_food",
            "food_drink.dining",
            "cafe",
            "food_drink.cafe",
            "fuel",
            "automotive.fuel",
            "school",
            "education_family.schools",
            "college",
            "education_family.classes",
            "pharmacy",
            "health_beauty.pharmacy",
            "cinema",
            "entertainment.cinema"
        ),
        KEY_OFFICE,
        Map.of("bank", "finance.banking", "telecom", "telecom.general"),
        KEY_LEISURE,
        Map.of("fitness_centre", "health_beauty.fitness")
    );

    private OsmCategoryMapper() {}

    /**
     * Returns the taxonomy v1 domain code for the supplied OSM tags, or {@link #FALLBACK_CODE} when nothing maps.
     *
     * @param tags OSM element tags; may be {@code null} or empty
     * @return taxonomy v1 {@code DOMAIN} code
     */
    public static String toTaxonomyCode(Map<String, String> tags) {
        if (tags == null || tags.isEmpty()) {
            return FALLBACK_CODE;
        }
        for (String key : KEY_PRIORITY) {
            String raw = tags.get(key);
            if (raw == null) {
                continue;
            }
            String value = raw.trim().toLowerCase(Locale.ROOT);
            if (value.isEmpty()) {
                continue;
            }
            if (KEY_CRAFT.equals(key)) {
                return CRAFT_CODE;
            }
            Map<String, String> perKey = MAPPINGS.get(key);
            if (perKey == null) {
                continue;
            }
            String mapped = perKey.get(value);
            if (mapped != null) {
                return mapped;
            }
        }
        return FALLBACK_CODE;
    }
}
