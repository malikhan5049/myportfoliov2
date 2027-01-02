package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.repository.BusinessPlace;
import com.okta.developer.mfg.repository.MatchAnchor;
import com.okta.developer.mfg.repository.OfferMatch;
import com.okta.developer.mfg.repository.OfferMatchProfile;
import com.okta.developer.mfg.repository.OfferMatchTermRow;
import com.okta.developer.mfg.repository.OfferSummary;
import com.okta.developer.mfg.service.importer.CityRegistry;
import com.okta.developer.mfg.util.BrandNormalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OfferMatchServiceTest {

    private static final double USER_LAT = 24.7136;
    private static final double USER_LON = 46.6753;
    private static final double RIYADH_LAT = 24.7136;
    private static final double RIYADH_LON = 46.6753;
    private static final String ARABIC_LULU = "\u0644\u0648\u0644\u0648";

    private final CityRegistry cityRegistry = new CityRegistry();
    private final OfferMatchService service = new OfferMatchService(cityRegistry);

    @Test
    void explicit_branch_must_be_the_matching_nearby_branch() {
        OfferSummary offer = offer(1L, 9001L, null, null);
        BusinessPlace branchPlace = place(501L, 9001L, "lulu", "LuLu Branch", null, null, 24.72, 46.68, 612.6, "INTERNAL");
        BusinessPlace otherBranch = place(502L, 9002L, "lulu", "LuLu Other Branch", null, null, 24.71, 46.67, 100.0, "INTERNAL");
        BusinessPlace osmBrand = place(4812L, null, "lulu", "LuLu", null, null, 24.7121, 46.6732, 200.0, "OSM");

        OfferMatchOutcome matched = service.evaluate(
            offer,
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(branchPlace, otherBranch, osmBrand))
        );

        assertThat(matched.eligible()).isTrue();
        OfferMatch match = matched.match();
        assertThat(match.method()).isEqualTo("BRANCH");
        assertThat(match.reasonCode()).isEqualTo("EXPLICIT_BRANCH");
        assertThat(match.confidence()).isEqualByComparingTo("1.00");
        assertThat(match.restriction()).isEqualTo("BRANCH");
        assertThat(match.restrictionMatch()).isNull();
        assertThat(match.distanceMetres()).isEqualTo(613);
        assertThat(matched.anchorType()).isEqualTo("BRANCH");
        assertThat(matched.distanceMetres()).isEqualTo(613.0);
        MatchAnchor anchor = match.anchor();
        assertThat(anchor.type()).isEqualTo("BRANCH");
        assertThat(anchor.businessPlaceId()).isNull();
        assertThat(anchor.nameEn()).isEqualTo("LuLu Branch");
        assertThat(anchor.latitude()).isEqualTo(24.72);
        assertThat(anchor.longitude()).isEqualTo(46.68);
        assertThat(anchor.source()).isEqualTo("INTERNAL");

        OfferMatchOutcome sameBrandOtherBranchOnly = service.evaluate(
            offer,
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(otherBranch, osmBrand))
        );
        assertThat(sameBrandOtherBranchOnly.eligible()).isFalse();
        assertThat(sameBrandOtherBranchOnly.match().anchor()).isNull();
        assertThat(sameBrandOtherBranchOnly.anchorType()).isEqualTo("NONE");
        assertThat(sameBrandOtherBranchOnly.distanceMetres()).isNull();

        OfferMatchOutcome noNearbyBranch = service.evaluate(offer, profile("lulu", null, brandTerm("lulu")), nearby(List.of(osmBrand)));
        assertThat(noNearbyBranch.eligible()).isFalse();
    }

    @Test
    void explicit_branch_and_city_both_must_pass() {
        OfferSummary offer = offer(2L, 9001L, "RIYADH", null);
        BusinessPlace branchPlace = place(501L, 9001L, "lulu", "LuLu Branch", null, null, 24.72, 46.68, 500.0, "INTERNAL");

        OfferMatchOutcome inside = service.evaluate(
            offer,
            profile("lulu", null),
            context(USER_LAT, USER_LON, List.of(branchPlace), cityResolutions(new CityResolver.CityResolution("RIYADH", true, false)))
        );
        assertThat(inside.eligible()).isTrue();
        assertThat(inside.match().method()).isEqualTo("BRANCH");
        assertThat(inside.match().reasonCode()).isEqualTo("EXPLICIT_BRANCH");
        assertThat(inside.match().confidence()).isEqualByComparingTo("1.00");
        assertThat(inside.match().restriction()).isEqualTo("BRANCH_AND_CITY");
        assertThat(inside.match().restrictionMatch()).isNull();
        assertThat(inside.match().distanceMetres()).isEqualTo(500);
        assertThat(inside.anchorType()).isEqualTo("BRANCH");

        OfferMatchOutcome centreFallback = service.evaluate(
            offer,
            profile("lulu", null),
            context(USER_LAT, USER_LON, List.of(branchPlace), cityResolutions(new CityResolver.CityResolution("RIYADH", true, true)))
        );
        assertThat(centreFallback.eligible()).isTrue();
        assertThat(centreFallback.match().restriction()).isEqualTo("BRANCH_AND_CITY");
        assertThat(centreFallback.match().restrictionMatch()).isEqualTo("CITY_CENTRE_PROXIMITY");

        OfferMatchOutcome outsideCity = service.evaluate(
            offer,
            profile("lulu", null),
            context(USER_LAT, USER_LON, List.of(branchPlace), cityResolutions(new CityResolver.CityResolution("RIYADH", false, false)))
        );
        assertThat(outsideCity.eligible()).isFalse();

        OfferMatchOutcome missingResolution = service.evaluate(
            offer,
            profile("lulu", null),
            context(USER_LAT, USER_LON, List.of(branchPlace), Map.of())
        );
        assertThat(missingResolution.eligible()).isFalse();
    }

    @Test
    void explicit_city_uses_city_centroid_when_no_business_matches_and_reports_centre_proximity() {
        OfferSummary offer = offer(3L, null, "RIYADH", null);
        OfferMatchProfile profile = profile("brandx", null, product("laptop"));
        BusinessPlace nonMatching = place(600L, null, "other", "Other Shop", null, null, 24.7, 46.67, 300.0, "OSM");
        CityRegistry.City riyadh = cityRegistry.byKey("RIYADH").orElseThrow();

        OfferMatchOutcome centroid = service.evaluate(
            offer,
            profile,
            context(RIYADH_LAT, RIYADH_LON, List.of(nonMatching), cityResolutions(new CityResolver.CityResolution("RIYADH", true, true)))
        );

        assertThat(centroid.eligible()).isTrue();
        OfferMatch match = centroid.match();
        assertThat(match.method()).isEqualTo("CITY");
        assertThat(match.reasonCode()).isEqualTo("CITY_OFFER");
        assertThat(match.confidence()).isEqualByComparingTo("0.95");
        assertThat(match.restriction()).isEqualTo("CITY");
        assertThat(match.restrictionMatch()).isEqualTo("CITY_CENTRE_PROXIMITY");
        assertThat(match.distanceMetres()).isEqualTo(0);
        assertThat(centroid.anchorType()).isEqualTo("CITY");
        assertThat(centroid.distanceMetres()).isEqualTo(0.0);
        MatchAnchor anchor = match.anchor();
        assertThat(anchor.type()).isEqualTo("CITY");
        assertThat(anchor.businessPlaceId()).isNull();
        assertThat(anchor.nameEn()).isEqualTo(riyadh.nameEn());
        assertThat(anchor.nameAr()).isEqualTo(riyadh.nameAr());
        assertThat(anchor.latitude()).isEqualTo(riyadh.latitude());
        assertThat(anchor.longitude()).isEqualTo(riyadh.longitude());
        assertThat(anchor.source()).isEqualTo("CITY");

        OfferMatchOutcome boundary = service.evaluate(
            offer,
            profile,
            context(RIYADH_LAT, RIYADH_LON, List.of(), cityResolutions(new CityResolver.CityResolution("RIYADH", true, false)))
        );
        assertThat(boundary.eligible()).isTrue();
        assertThat(boundary.match().method()).isEqualTo("CITY");
        assertThat(boundary.match().anchor().type()).isEqualTo("CITY");
        assertThat(boundary.match().restrictionMatch()).isNull();

        OfferMatchOutcome outside = service.evaluate(
            offer,
            profile,
            context(RIYADH_LAT, RIYADH_LON, List.of(), cityResolutions(new CityResolver.CityResolution("RIYADH", false, false)))
        );
        assertThat(outside.eligible()).isFalse();

        OfferMatchOutcome absent = service.evaluate(offer, profile, context(RIYADH_LAT, RIYADH_LON, List.of(), Map.of()));
        assertThat(absent.eligible()).isFalse();
    }

    @Test
    void explicit_city_anchors_at_matching_business_when_present() {
        OfferSummary offer = offer(4L, null, "RIYADH", null);
        BusinessPlace lulu = place(4812L, null, "lulu", "LuLu", null, null, 24.7121, 46.6732, 820.0, "OSM");
        BusinessPlace nearerOther = place(4813L, null, "other", "Other Shop", null, null, 24.713, 46.674, 50.0, "OSM");

        OfferMatchOutcome business = service.evaluate(
            offer,
            profile("lulu", null, brandTerm("lulu")),
            context(USER_LAT, USER_LON, List.of(lulu, nearerOther), cityResolutions(new CityResolver.CityResolution("RIYADH", true, false)))
        );

        assertThat(business.eligible()).isTrue();
        OfferMatch match = business.match();
        assertThat(match.method()).isEqualTo("CITY");
        assertThat(match.reasonCode()).isEqualTo("CITY_OFFER");
        assertThat(match.confidence()).isEqualByComparingTo("0.95");
        assertThat(match.restriction()).isEqualTo("CITY");
        assertThat(match.restrictionMatch()).isNull();
        assertThat(match.distanceMetres()).isEqualTo(820);
        assertThat(business.anchorType()).isEqualTo("BUSINESS");
        assertThat(match.anchor().type()).isEqualTo("BUSINESS");
        assertThat(match.anchor().businessPlaceId()).isEqualTo(4812L);
        assertThat(match.anchor().source()).isEqualTo("OSM");

        BusinessPlace internal = place(700L, 9001L, "lulu", "LuLu Internal", null, null, 24.713, 46.672, null, "INTERNAL");
        int expectedDistance = (int) Math.round(CityResolver.haversineMetres(USER_LAT, USER_LON, 24.713, 46.672));
        OfferMatchOutcome internalAnchor = service.evaluate(
            offer,
            profile("lulu", null),
            context(USER_LAT, USER_LON, List.of(internal), cityResolutions(new CityResolver.CityResolution("RIYADH", true, false)))
        );
        assertThat(internalAnchor.match().anchor().source()).isEqualTo("INTERNAL");
        assertThat(internalAnchor.match().distanceMetres()).isEqualTo(expectedDistance);
    }

    @Test
    void brand_match_is_lulu_english_and_arabic_alias_through_brand_key() {
        BusinessPlace luluEn = place(1L, null, "lulu", "LuLu", null, null, 24.7121, 46.6732, 820.0, "OSM");
        OfferMatchOutcome english = service.evaluate(
            offer(5L, null, null, null),
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(luluEn))
        );
        assertThat(english.eligible()).isTrue();
        assertThat(english.match().method()).isEqualTo("BRAND");
        assertThat(english.match().reasonCode()).isEqualTo("NEARBY_BRAND");
        assertThat(english.match().confidence()).isEqualByComparingTo("0.90");
        assertThat(english.match().restriction()).isEqualTo("NONE");
        assertThat(english.match().restrictionMatch()).isNull();
        assertThat(english.match().distanceMetres()).isEqualTo(820);
        assertThat(english.anchorType()).isEqualTo("BUSINESS");
        assertThat(english.match().anchor().type()).isEqualTo("BUSINESS");
        assertThat(english.match().anchor().businessPlaceId()).isEqualTo(1L);
        assertThat(english.match().anchor().nameEn()).isEqualTo("LuLu");
        assertThat(english.match().anchor().source()).isEqualTo("OSM");

        BusinessPlace luluAr = place(2L, null, "lulu", null, ARABIC_LULU, null, null, 24.7121, 46.6732, 500.0, "OSM");
        OfferMatchOutcome arabic = service.evaluate(
            offer(6L, null, null, null),
            profile("lulu", null, brandTerm(ARABIC_LULU)),
            nearby(List.of(luluAr))
        );
        assertThat(arabic.eligible()).isTrue();
        assertThat(arabic.match().method()).isEqualTo("BRAND");
        assertThat(arabic.match().reasonCode()).isEqualTo("NEARBY_BRAND");
        assertThat(arabic.match().anchor().nameAr()).isEqualTo(ARABIC_LULU);
        assertThat(arabic.match().distanceMetres()).isEqualTo(500);

        BusinessPlace tamimi = place(3L, null, "tamimi", "Tamimi Markets", null, null, 24.7, 46.67, 200.0, "OSM");
        OfferMatchOutcome differentBrand = service.evaluate(
            offer(7L, null, null, null),
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(tamimi))
        );
        assertThat(differentBrand.eligible()).isTrue();
        assertThat(differentBrand.match().method()).isEqualTo("NONE");
        assertThat(differentBrand.match().reasonCode()).isEqualTo("NO_MATCH");
        assertThat(differentBrand.match().confidence()).isEqualByComparingTo("0.00");
        assertThat(differentBrand.match().anchor()).isNull();
        assertThat(differentBrand.anchorType()).isEqualTo("NONE");
        assertThat(differentBrand.distanceMetres()).isNull();
    }

    @Test
    void product_website_and_category_matches_use_expected_confidences_and_reasons() {
        BusinessPlace laptopStore = place(10L, null, "jarir", "Jarir Laptop Store", null, null, 24.7, 46.67, 350.4, "OSM");
        OfferMatchOutcome productExact = service.evaluate(
            offer(8L, null, null, null),
            profile(null, null, product("laptop")),
            nearby(List.of(laptopStore))
        );
        assertThat(productExact.eligible()).isTrue();
        assertThat(productExact.match().method()).isEqualTo("PRODUCT_EXACT");
        assertThat(productExact.match().reasonCode()).isEqualTo("NEARBY_PRODUCT");
        assertThat(productExact.match().confidence()).isEqualByComparingTo("0.85");
        assertThat(productExact.match().restriction()).isEqualTo("NONE");
        assertThat(productExact.match().restrictionMatch()).isNull();
        assertThat(productExact.match().distanceMetres()).isEqualTo(350);
        assertThat(productExact.anchorType()).isEqualTo("BUSINESS");
        assertThat(productExact.match().anchor().businessPlaceId()).isEqualTo(10L);

        BusinessPlace extraStore = place(11L, null, "extra", "Extra Stores", null, null, 24.7, 46.67, 420.2, "OSM");
        OfferMatchOutcome brandTermExact = service.evaluate(
            offer(9L, null, null, null),
            profile(null, null, brandTerm("extra")),
            nearby(List.of(extraStore))
        );
        assertThat(brandTermExact.match().method()).isEqualTo("PRODUCT_EXACT");
        assertThat(brandTermExact.match().reasonCode()).isEqualTo("NEARBY_PRODUCT");
        assertThat(brandTermExact.match().confidence()).isEqualByComparingTo("0.85");

        BusinessPlace websiteStore = place(12L, null, null, "Some Store", null, "lulu.com", 24.7, 46.67, 425.0, "OSM");
        OfferMatchOutcome website = service.evaluate(
            offer(10L, null, null, null),
            profile(null, "https://www.LuLu.com/deals"),
            nearby(List.of(websiteStore))
        );
        assertThat(website.eligible()).isTrue();
        assertThat(website.match().method()).isEqualTo("WEBSITE");
        assertThat(website.match().reasonCode()).isEqualTo("NEARBY_WEBSITE");
        assertThat(website.match().confidence()).isEqualByComparingTo("0.80");
        assertThat(website.match().distanceMetres()).isEqualTo(425);
        assertThat(website.anchorType()).isEqualTo("BUSINESS");

        BusinessPlace grocery = place(13L, null, null, "Corner Market", "food_drink.grocery", null, 24.7, 46.67, 600.6, "OSM");
        OfferMatchOutcome category = service.evaluate(
            offer(11L, null, null, null),
            profile(null, null, product("milk")),
            nearby(List.of(grocery))
        );
        assertThat(category.eligible()).isTrue();
        assertThat(category.match().method()).isEqualTo("PRODUCT_CATEGORY");
        assertThat(category.match().reasonCode()).isEqualTo("PRODUCT_CATEGORY");
        assertThat(category.match().confidence()).isEqualByComparingTo("0.60");
        assertThat(category.match().distanceMetres()).isEqualTo(601);
        assertThat(category.anchorType()).isEqualTo("BUSINESS");
        assertThat(category.match().anchor().businessPlaceId()).isEqualTo(13L);
    }

    @Test
    void generic_keyword_alone_never_creates_an_anchor() {
        BusinessPlace lulu = place(20L, null, "lulu", "LuLu", "food_drink.grocery", "lulu.com", 24.71, 46.67, 300.0, "OSM");

        OfferMatchOutcome keyword = service.evaluate(
            offer(12L, null, null, null),
            profile(null, null, keyword("sale")),
            nearby(List.of(lulu))
        );
        assertThat(keyword.eligible()).isTrue();
        assertThat(keyword.match().method()).isEqualTo("KEYWORD");
        assertThat(keyword.match().reasonCode()).isEqualTo("KEYWORD_ONLY");
        assertThat(keyword.match().confidence()).isEqualByComparingTo("0.20");
        assertThat(keyword.match().restriction()).isEqualTo("NONE");
        assertThat(keyword.match().restrictionMatch()).isNull();
        assertThat(keyword.match().anchor()).isNull();
        assertThat(keyword.match().distanceMetres()).isNull();
        assertThat(keyword.anchorType()).isEqualTo("NONE");
        assertThat(keyword.distanceMetres()).isNull();

        OfferMatchOutcome none = service.evaluate(offer(13L, null, null, null), profile(null, null), nearby(List.of(lulu)));
        assertThat(none.eligible()).isTrue();
        assertThat(none.match().method()).isEqualTo("NONE");
        assertThat(none.match().reasonCode()).isEqualTo("NO_MATCH");
        assertThat(none.match().confidence()).isEqualByComparingTo("0.00");
        assertThat(none.match().anchor()).isNull();
        assertThat(none.anchorType()).isEqualTo("NONE");
        assertThat(none.distanceMetres()).isNull();

        OfferMatchOutcome unmatchedProduct = service.evaluate(
            offer(14L, null, null, null),
            profile(null, null, product("laptop")),
            nearby(List.of(lulu))
        );
        assertThat(unmatchedProduct.match().method()).isEqualTo("NONE");
        assertThat(unmatchedProduct.match().reasonCode()).isEqualTo("NO_MATCH");
        assertThat(unmatchedProduct.match().confidence()).isEqualByComparingTo("0.00");
        assertThat(unmatchedProduct.match().anchor()).isNull();
        assertThat(unmatchedProduct.anchorType()).isEqualTo("NONE");
    }

    @Test
    void explicit_restriction_overrides_brand_match() {
        BusinessPlace luluBrand = place(4812L, null, "lulu", "LuLu", null, null, 24.7121, 46.6732, 120.0, "OSM");

        OfferMatchOutcome branchOutside = service.evaluate(
            offer(15L, 9001L, null, null),
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(luluBrand))
        );
        assertThat(branchOutside.eligible()).isFalse();
        assertThat(branchOutside.match().anchor()).isNull();
        assertThat(branchOutside.anchorType()).isEqualTo("NONE");
        assertThat(branchOutside.distanceMetres()).isNull();

        OfferMatchOutcome cityOutside = service.evaluate(
            offer(16L, null, "JEDDAH", null),
            profile("lulu", null, brandTerm("lulu")),
            context(USER_LAT, USER_LON, List.of(luluBrand), cityResolutions(new CityResolver.CityResolution("JEDDAH", false, false)))
        );
        assertThat(cityOutside.eligible()).isFalse();
        assertThat(cityOutside.match().anchor()).isNull();
        assertThat(cityOutside.anchorType()).isEqualTo("NONE");
    }

    @Test
    void anchor_selection_picks_nearest_business_for_brand_and_one_anchor_only() {
        BusinessPlace farLulu = place(4812L, null, "lulu", "LuLu Far", null, null, 24.72, 46.68, 820.0, "OSM");
        BusinessPlace nearLulu = place(4813L, null, "lulu", "LuLu Near", null, null, 24.714, 46.676, 400.4, "OSM");

        OfferMatchOutcome picked = service.evaluate(
            offer(17L, null, null, null),
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(farLulu, nearLulu))
        );
        assertThat(picked.eligible()).isTrue();
        assertThat(picked.match().method()).isEqualTo("BRAND");
        assertThat(picked.match().anchor().businessPlaceId()).isEqualTo(4813L);
        assertThat(picked.match().anchor().nameEn()).isEqualTo("LuLu Near");
        assertThat(picked.match().distanceMetres()).isEqualTo(400);
        assertThat(picked.distanceMetres()).isEqualTo(400.0);

        BusinessPlace tieHigherId = place(50L, null, "lulu", "LuLu Beta", null, null, 24.714, 46.676, 300.0, "OSM");
        BusinessPlace tieLowerId = place(40L, null, "lulu", "LuLu Alpha", null, null, 24.715, 46.677, 300.0, "OSM");
        OfferMatchOutcome tieBreak = service.evaluate(
            offer(18L, null, null, null),
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(tieHigherId, tieLowerId))
        );
        assertThat(tieBreak.match().anchor().businessPlaceId()).isEqualTo(40L);
        assertThat(tieBreak.match().anchor().nameEn()).isEqualTo("LuLu Alpha");

        BusinessPlace nearBrand = place(99L, null, "lulu", "LuLu Near", null, null, 24.714, 46.676, 50.0, "OSM");
        BusinessPlace branchFar = place(100L, 9001L, "lulu", "LuLu Branch", null, null, 24.72, 46.68, 700.0, "INTERNAL");
        OfferMatchOutcome explicit = service.evaluate(
            offer(19L, 9001L, null, null),
            profile("lulu", null, brandTerm("lulu")),
            nearby(List.of(nearBrand, branchFar))
        );
        assertThat(explicit.eligible()).isTrue();
        assertThat(explicit.match().method()).isEqualTo("BRANCH");
        assertThat(explicit.match().anchor().type()).isEqualTo("BRANCH");
        assertThat(explicit.match().anchor().businessPlaceId()).isNull();
        assertThat(explicit.match().anchor().nameEn()).isEqualTo("LuLu Branch");
        assertThat(explicit.match().distanceMetres()).isEqualTo(700);
        assertThat(explicit.anchorType()).isEqualTo("BRANCH");
    }

    @Test
    void higher_priority_signal_wins_over_nearer_lower_priority_place() {
        BusinessPlace categoryPlace = place(30L, null, "shop", "Shop", "food_drink.grocery", null, 24.714, 46.676, 100.0, "OSM");
        BusinessPlace brandPlace = place(31L, null, "lulu", "LuLu", null, null, 24.72, 46.68, 500.0, "OSM");

        OfferMatchOutcome outcome = service.evaluate(
            offer(20L, null, null, null),
            profile("lulu", null, brandTerm("lulu"), product("milk")),
            nearby(List.of(categoryPlace, brandPlace))
        );
        assertThat(outcome.match().method()).isEqualTo("BRAND");
        assertThat(outcome.match().anchor().businessPlaceId()).isEqualTo(31L);
        assertThat(outcome.match().distanceMetres()).isEqualTo(500);
    }

    @Test
    void distance_falls_back_to_haversine_when_place_distance_is_missing() {
        BusinessPlace branchPlace = place(501L, 9001L, "lulu", "LuLu Branch", null, null, 24.72, 46.68, null, "INTERNAL");
        int expected = (int) Math.round(CityResolver.haversineMetres(USER_LAT, USER_LON, 24.72, 46.68));

        OfferMatchOutcome outcome = service.evaluate(offer(21L, 9001L, null, null), profile("lulu", null), nearby(List.of(branchPlace)));
        assertThat(outcome.eligible()).isTrue();
        assertThat(outcome.match().distanceMetres()).isEqualTo(expected);
        assertThat(outcome.distanceMetres()).isEqualTo((double) expected);
    }

    @Test
    void product_category_rules_follow_taxonomy_v1() {
        assertThat(ProductCategoryRules.compatible("milk", "food_drink.grocery")).isTrue();
        assertThat(ProductCategoryRules.compatible("rice", "shopping.marketplace")).isTrue();
        assertThat(ProductCategoryRules.compatible("groceries", "food_drink.grocery")).isTrue();
        assertThat(ProductCategoryRules.compatible("coffee", "food_drink.grocery")).isTrue();
        assertThat(ProductCategoryRules.compatible("coffee", "shopping.marketplace")).isTrue();
        assertThat(ProductCategoryRules.compatible("coffee", "food_drink.cafe")).isTrue();

        assertThat(ProductCategoryRules.compatible("iphone", "shopping.electronics")).isTrue();
        assertThat(ProductCategoryRules.compatible("laptop", "shopping.electronics")).isTrue();
        assertThat(ProductCategoryRules.compatible("headphones", "shopping.electronics")).isTrue();

        assertThat(ProductCategoryRules.compatible("burger", "food_drink.dining")).isTrue();
        assertThat(ProductCategoryRules.compatible("pizza", "food_drink.dining")).isTrue();
        assertThat(ProductCategoryRules.compatible("pizza", "food_drink.cafe")).isTrue();

        assertThat(ProductCategoryRules.compatible("school supplies", "education_family.schools")).isTrue();
        assertThat(ProductCategoryRules.compatible("school supplies", "shopping.kids_products")).isTrue();

        assertThat(ProductCategoryRules.compatible("tyres", "automotive.maintenance")).isTrue();
        assertThat(ProductCategoryRules.compatible("car tyre", "automotive.maintenance")).isTrue();
        assertThat(ProductCategoryRules.compatible("engine oil", "automotive.maintenance")).isTrue();
        assertThat(ProductCategoryRules.compatible("motor oil", "automotive.maintenance")).isTrue();
        assertThat(ProductCategoryRules.compatible("oil change", "automotive.maintenance")).isTrue();
        assertThat(ProductCategoryRules.compatible("car accessories", "automotive.maintenance")).isTrue();
        assertThat(ProductCategoryRules.compatible("brake pads", "automotive.maintenance")).isTrue();

        assertThat(ProductCategoryRules.compatible("olive oil", "food_drink.grocery")).isTrue();
        assertThat(ProductCategoryRules.compatible("cooking oil", "food_drink.grocery")).isTrue();
        assertThat(ProductCategoryRules.compatible("olive oil", "automotive.maintenance")).isFalse();
        assertThat(ProductCategoryRules.compatible("cooking oil", "automotive.maintenance")).isFalse();
        assertThat(ProductCategoryRules.compatible("oil", "automotive.maintenance")).isFalse();
        assertThat(ProductCategoryRules.compatible("accessories", "automotive.maintenance")).isFalse();
        assertThat(ProductCategoryRules.compatible("phone accessories", "automotive.maintenance")).isFalse();
        assertThat(ProductCategoryRules.compatible("mobile accessories", "automotive.maintenance")).isFalse();
        assertThat(ProductCategoryRules.compatible("phone accessories", "shopping.electronics")).isTrue();
        assertThat(ProductCategoryRules.compatible("mobile accessories", "shopping.electronics")).isTrue();

        assertThat(ProductCategoryRules.compatible("Milk", "food_drink.grocery")).isTrue();
        assertThat(ProductCategoryRules.compatible("milk", "food_drink.grocery.supermarket")).isTrue();
        assertThat(ProductCategoryRules.compatible("milk", "shopping.electronics")).isFalse();
        assertThat(ProductCategoryRules.compatible("laptop", "food_drink.grocery")).isFalse();
        assertThat(ProductCategoryRules.compatible("unknown", "food_drink.grocery")).isFalse();
        assertThat(ProductCategoryRules.compatible("milk", null)).isFalse();
        assertThat(ProductCategoryRules.compatible(null, "food_drink.grocery")).isFalse();
    }

    private static OfferSummary offer(Long id, Long branchId, String cityKey, OfferChannel channel) {
        return new OfferSummary(
            id,
            "offer-" + id,
            "Offer " + id,
            null,
            null,
            null,
            null,
            channel,
            null,
            null,
            null,
            null,
            null,
            null,
            "merchant",
            "Merchant",
            null,
            branchId,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            cityKey,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            List.of(),
            List.of(),
            List.of(),
            null,
            null,
            null,
            null,
            false
        );
    }

    private static BusinessPlace place(
        Long id,
        Long branchId,
        String brandKey,
        String nameEn,
        String categoryCode,
        String websiteHost,
        double latitude,
        double longitude,
        Double distanceMetres,
        String source
    ) {
        return place(id, branchId, brandKey, nameEn, null, categoryCode, websiteHost, latitude, longitude, distanceMetres, source);
    }

    private static BusinessPlace place(
        Long id,
        Long branchId,
        String brandKey,
        String nameEn,
        String nameAr,
        String categoryCode,
        String websiteHost,
        double latitude,
        double longitude,
        Double distanceMetres,
        String source
    ) {
        return new BusinessPlace(
            id,
            branchId,
            null,
            null,
            nameEn,
            nameAr,
            BrandNormalizer.normalize(nameEn),
            brandKey,
            categoryCode,
            websiteHost,
            null,
            null,
            latitude,
            longitude,
            source,
            distanceMetres
        );
    }

    private static OfferMatchProfile profile(String brandKey, String websiteHost, OfferMatchTermRow... terms) {
        return new OfferMatchProfile(1L, brandKey, null, websiteHost, List.of(terms));
    }

    private static OfferMatchTermRow product(String term) {
        return new OfferMatchTermRow(BrandNormalizer.normalize(term), "PRODUCT", 80, "title_en");
    }

    private static OfferMatchTermRow brandTerm(String term) {
        return new OfferMatchTermRow(BrandNormalizer.normalize(term), "BRAND", 100, "title_en");
    }

    private static OfferMatchTermRow keyword(String term) {
        return new OfferMatchTermRow(BrandNormalizer.normalize(term), "KEYWORD", 20, "title_en");
    }

    private static MatchContext nearby(List<BusinessPlace> places) {
        return context(USER_LAT, USER_LON, places, Map.of());
    }

    private static MatchContext context(
        double latitude,
        double longitude,
        List<BusinessPlace> places,
        Map<String, CityResolver.CityResolution> cityResolutions
    ) {
        return new MatchContext(latitude, longitude, 5000, "SA", places, cityResolutions);
    }

    private static Map<String, CityResolver.CityResolution> cityResolutions(CityResolver.CityResolution... resolutions) {
        Map<String, CityResolver.CityResolution> map = new LinkedHashMap<>();
        for (CityResolver.CityResolution resolution : resolutions) {
            map.put(resolution.cityKey(), resolution);
        }
        return map;
    }
}
