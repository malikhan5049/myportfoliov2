package com.okta.developer.mfg.service.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.repository.MatchAnchor;
import com.okta.developer.mfg.repository.OfferMatch;
import com.okta.developer.mfg.repository.OfferSummary;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class OfferRankingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final OfferRankingService ranking = new OfferRankingService(CLOCK);

    private static OfferSummary summary(
        long id,
        String sourceId,
        Integer sourcePriority,
        OfferMatch match,
        OfferChannel channel,
        Instant lastObservedAt,
        Double distanceMetres,
        String titleEn,
        String cityKey,
        Long branchId,
        String merchantNameEn,
        String brandKey,
        String dedupeKey,
        OfferConfidence confidence
    ) {
        return new OfferSummary(
            id,
            "offer-" + id,
            titleEn,
            null,
            titleEn == null ? null : titleEn + " summary",
            null,
            OfferCategory.GROCERY,
            channel,
            OfferCondition.SERVICE,
            null,
            null,
            "SAR",
            null,
            null,
            "merchant-" + id,
            merchantNameEn,
            null,
            branchId,
            null,
            null,
            distanceMetres,
            "https://example.test/offers/" + id,
            NOW,
            confidence,
            null,
            EligibilityKind.NONE,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            "SA",
            "COUNTRY",
            cityKey,
            "Source " + sourceId,
            null,
            null,
            sourcePriority,
            dedupeKey,
            lastObservedAt,
            sourceId,
            List.of(),
            List.of(),
            List.of(),
            brandKey,
            match,
            null,
            null,
            false
        );
    }

    private static OfferSummary basic(long id, String sourceId, int priority, OfferChannel channel, String title) {
        return summary(id, sourceId, priority, null, channel, NOW, null, title, null, null, "Merchant " + id, null, "d-" + id, null);
    }

    private static List<Long> ids(List<OfferSummary> offers) {
        return offers.stream().map(OfferSummary::id).toList();
    }

    @Test
    void comparator_orders_branch_then_city_then_brand_then_product_then_category_then_unanchored_online_then_unmatched() {
        MatchAnchor anchor = new MatchAnchor("BRANCH", 1L, "Place", null, 24.7, 46.6, "seed");
        OfferMatch branchMatch = new OfferMatch("BRANCH", "R1", new BigDecimal("0.9"), null, null, anchor, 100);
        OfferMatch cityMatch = new OfferMatch("CITY", "R2", new BigDecimal("0.8"), null, null, null, 200);
        OfferMatch brandMatch = new OfferMatch("BRAND", "R3", new BigDecimal("0.8"), null, null, anchor, 100);
        OfferMatch productExact = new OfferMatch("PRODUCT_EXACT", "R4", new BigDecimal("0.8"), null, null, anchor, 100);
        OfferMatch website = new OfferMatch("WEBSITE", "R5", new BigDecimal("0.8"), null, null, anchor, 100);
        OfferMatch productCategory = new OfferMatch("PRODUCT_CATEGORY", "R6", new BigDecimal("0.8"), null, null, anchor, 100);

        List<OfferSummary> offers = new ArrayList<>(
            List.of(
                summary(10, "s", 100, null, OfferChannel.IN_STORE, NOW, 500.0, "Unmatched", null, null, "Merch 10", null, "d10", null),
                summary(9, "s", 100, null, OfferChannel.ONLINE, NOW, null, "Online", null, null, "Merch 9", null, "d9", null),
                summary(8, "s", 100, productCategory, OfferChannel.IN_STORE, NOW, 500.0, "Cat", null, null, "Merch 8", null, "d8", null),
                summary(7, "s", 100, website, OfferChannel.IN_STORE, NOW, 500.0, "Web", null, null, "Merch 7", null, "d7", null),
                summary(6, "s", 100, productExact, OfferChannel.IN_STORE, NOW, 500.0, "Exact", null, null, "Merch 6", null, "d6", null),
                summary(5, "s", 100, brandMatch, OfferChannel.IN_STORE, NOW, 500.0, "Brand", null, null, "Merch 5", null, "d5", null),
                summary(4, "s", 100, null, OfferChannel.IN_STORE, NOW, 300.0, "City", "RIYADH", null, "Merch 4", null, "d4", null),
                summary(3, "s", 100, cityMatch, OfferChannel.IN_STORE, NOW, 200.0, "CityMatch", null, null, "Merch 3", null, "d3", null),
                summary(2, "s", 100, branchMatch, OfferChannel.IN_STORE, NOW, 900.0, "BranchMatch", null, null, "Merch 2", null, "d2", null),
                summary(1, "s", 100, null, OfferChannel.IN_STORE, NOW, 700.0, "BranchHeuristic", null, 42L, "Merch 1", null, "d1", null)
            )
        );
        Collections.shuffle(offers, new Random(42));

        List<OfferSummary> ranked = ranking.rank(offers, null);

        assertThat(ids(ranked)).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L);
    }

    @Test
    void freshness_buckets_tie_break_after_text_relevance_and_distance() {
        OfferSummary fresh = summary(1, "s", 100, null, OfferChannel.ONLINE, NOW, null, "Coffee fresh", null, null, "Cafe", null, "d1", OfferConfidence.HIGH);
        OfferSummary twoDays = summary(2, "s", 100, null, OfferChannel.ONLINE, NOW.minus(Duration.ofDays(2)), null, "Coffee two", null, null, "Cafe", null, "d2", OfferConfidence.HIGH);
        OfferSummary fiveDays = summary(3, "s", 100, null, OfferChannel.ONLINE, NOW.minus(Duration.ofDays(5)), null, "Coffee five", null, null, "Cafe", null, "d3", OfferConfidence.HIGH);

        assertThat(ids(ranking.rank(List.of(fiveDays, twoDays, fresh), "coffee"))).containsExactly(1L, 2L, 3L);

        OfferSummary nearLowConfidence = summary(4, "s", 100, null, OfferChannel.IN_STORE, NOW, 100.0, "Deal near", null, 1L, "M", null, "d4", OfferConfidence.LOW);
        OfferSummary farHighConfidence = summary(5, "s", 100, null, OfferChannel.IN_STORE, NOW, 200.0, "Deal far", null, 1L, "M", null, "d5", OfferConfidence.HIGH);

        assertThat(ids(ranking.rank(List.of(farHighConfidence, nearLowConfidence), null))).containsExactly(4L, 5L);
    }

    @Test
    void deterministic_under_equal_timestamps_uses_source_priority_then_source_id_then_offer_id() {
        OfferSummary lowPriority = basic(10, "a", 20, OfferChannel.ONLINE, "Same");
        OfferSummary highPriorityB = basic(11, "b", 10, OfferChannel.ONLINE, "Same");
        OfferSummary highPriorityA2 = basic(12, "a", 10, OfferChannel.ONLINE, "Same");
        OfferSummary highPriorityA1 = basic(13, "a", 10, OfferChannel.ONLINE, "Same");

        List<OfferSummary> ranked = ranking.rank(List.of(lowPriority, highPriorityB, highPriorityA2, highPriorityA1), null);

        assertThat(ids(ranked)).containsExactly(12L, 13L, 11L, 10L);
    }

    @Test
    void source_quota_is_at_least_two_at_six_seventeen_at_fifty_and_forty_at_one_twenty() {
        assertThat(OfferRankingService.sourceQuota(6)).isEqualTo(2);
        assertThat(OfferRankingService.sourceQuota(50)).isEqualTo(17);
        assertThat(OfferRankingService.sourceQuota(120)).isEqualTo(40);
        assertThat(OfferRankingService.sourceQuota(1)).isEqualTo(1);
    }

    @Test
    void serving_dedupe_key_prefers_dedupe_key_and_falls_back_to_source_and_id() {
        OfferSummary keyed = summary(7, "src-a", 100, null, OfferChannel.ONLINE, NOW, null, "Keyed", null, null, "M", null, "  canonical-key  ", null);
        OfferSummary unkeyed = summary(8, "src-b", 100, null, OfferChannel.ONLINE, NOW, null, "Unkeyed", null, null, "M", null, "   ", null);

        assertThat(OfferRankingService.servingDedupeKey(keyed)).isEqualTo("canonical-key");
        assertThat(OfferRankingService.servingDedupeKey(unkeyed)).isEqualTo("source:src-b:id:8");
    }

    @Test
    void diversity_limits_each_source_in_first_pass_and_fills_normally() {
        List<OfferSummary> ranked = new ArrayList<>();
        long id = 1;
        for (int round = 0; round < 3; round++) {
            for (String source : List.of("s1", "s2", "s3", "s4")) {
                ranked.add(basic(id, source, 100, OfferChannel.ONLINE, "Offer " + id));
                id++;
            }
        }

        List<OfferSummary> diversified = ranking.diversify(ranked, 6);

        assertThat(diversified).hasSize(12);
        Map<String, Long> firstSixPerSource = diversified
            .stream()
            .limit(6)
            .collect(Collectors.groupingBy(OfferSummary::sourceId, Collectors.counting()));
        assertThat(firstSixPerSource.values()).allMatch(count -> count <= 2);
        assertThat(firstSixPerSource).hasSizeGreaterThanOrEqualTo(3);
        assertThat(diversified.stream().limit(4).map(OfferSummary::sourceId).toList()).containsExactly("s1", "s2", "s3", "s4");
        assertThat(ids(diversified)).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L, 12L);

        List<OfferSummary> singleSource = List.of(
            basic(1, "only", 100, OfferChannel.ONLINE, "One"),
            basic(2, "only", 100, OfferChannel.ONLINE, "Two"),
            basic(3, "only", 100, OfferChannel.ONLINE, "Three"),
            basic(4, "only", 100, OfferChannel.ONLINE, "Four")
        );
        assertThat(ranking.diversify(singleSource, 3)).containsExactlyElementsOf(singleSource);
    }

    @Test
    void page_slices_global_stream_by_offset_and_limit() {
        List<OfferSummary> diversified = new ArrayList<>();
        for (long id = 1; id <= 10; id++) {
            diversified.add(basic(id, "s" + ((id - 1) % 3), 100, OfferChannel.ONLINE, "Offer " + id));
        }

        List<OfferSummary> first = ranking.page(diversified, 0, 3);
        List<OfferSummary> second = ranking.page(diversified, 3, 3);
        List<OfferSummary> third = ranking.page(diversified, 6, 3);
        List<OfferSummary> tail = ranking.page(diversified, 9, 3);

        assertThat(ids(first)).containsExactly(1L, 2L, 3L);
        assertThat(ids(second)).containsExactly(4L, 5L, 6L);
        assertThat(ids(third)).containsExactly(7L, 8L, 9L);
        assertThat(ids(tail)).containsExactly(10L);
        assertThat(ids(first)).doesNotContainAnyElementsOf(ids(second));
        assertThat(ids(second)).doesNotContainAnyElementsOf(ids(third));
        assertThat(ranking.page(diversified, 20, 3)).isEmpty();
        assertThat(ids(ranking.page(diversified, -5, 3))).containsExactly(1L, 2L, 3L);
    }
}
