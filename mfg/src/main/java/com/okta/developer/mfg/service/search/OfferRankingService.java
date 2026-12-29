package com.okta.developer.mfg.service.search;

import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.repository.OfferMatch;
import com.okta.developer.mfg.repository.OfferSummary;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Orders, deduplicates and diversifies the global offer stream.
 *
 * <p>The comparator is a deterministic lexicographic order: match strength tier (branch, city, brand, product,
 * category, unanchored online, unmatched), then text relevance to {@code q}, freshness bucket, distance, match
 * confidence, source priority, source id and offer id. Every tie-break ends on a stable key so equal inputs always
 * produce the same page order.
 *
 * <p>Diversification is a two-pass reorder that never drops rows: the first pass admits at most
 * {@code max(1, ceil(limit / 3))} rows per source, and the second pass appends the remaining rows in rank order.
 * Pagination slices the diversified stream after diversification, keeping pages disjoint and stable across offsets.
 */
@Service
public class OfferRankingService {

    private static final int TIER_BRANCH = 0;
    private static final int TIER_CITY = 1;
    private static final int TIER_BRAND = 2;
    private static final int TIER_PRODUCT_EXACT = 3;
    private static final int TIER_WEBSITE = 4;
    private static final int TIER_PRODUCT_CATEGORY = 5;
    private static final int TIER_UNANCHORED_ONLINE = 6;
    private static final int TIER_UNMATCHED = 7;

    private static final Duration ONE_DAY = Duration.ofHours(24);
    private static final Duration THREE_DAYS = Duration.ofDays(3);
    private static final Duration SEVEN_DAYS = Duration.ofDays(7);

    private final Clock clock;

    public OfferRankingService(Clock clock) {
        this.clock = clock;
    }

    /** Builds the ranking comparator for the query term {@code q}; a blank term disables text relevance. */
    public Comparator<OfferSummary> comparator(String q) {
        String normalizedQuery = normalize(q);
        String term = normalizedQuery.isEmpty() ? null : normalizedQuery;
        Instant now = clock.instant();
        return Comparator
            .comparingInt(OfferRankingService::tier)
            .thenComparingInt(offer -> textRelevance(offer, term))
            .thenComparingInt(offer -> freshnessBucket(offer, now))
            .thenComparing(OfferSummary::distanceMetres, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(
                offer -> offer.match() == null ? null : offer.match().confidence(),
                Comparator.nullsLast(Comparator.reverseOrder())
            )
            .thenComparing(OfferSummary::sourcePriority, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(OfferSummary::sourceId, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(OfferSummary::id, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    /** Returns a sorted copy of {@code candidates} under {@link #comparator(String)}. */
    public List<OfferSummary> rank(List<OfferSummary> candidates, String q) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        List<OfferSummary> sorted = new ArrayList<>(candidates);
        sorted.sort(comparator(q));
        return List.copyOf(sorted);
    }

    /**
     * Reorders the ranked stream so no source takes more than {@link #sourceQuota(int)} of the first pass; overflow
     * from over-represented sources is appended afterwards in rank order. Never drops or adds rows.
     */
    public List<OfferSummary> diversify(List<OfferSummary> ranked, int limit) {
        if (ranked == null || ranked.isEmpty()) {
            return List.of();
        }
        int quota = sourceQuota(limit);
        Map<String, Integer> counts = new LinkedHashMap<>();
        List<OfferSummary> selected = new ArrayList<>(ranked.size());
        List<OfferSummary> overflow = new ArrayList<>();
        for (OfferSummary offer : ranked) {
            String source = sourceKey(offer);
            int count = counts.getOrDefault(source, 0);
            if (count < quota) {
                counts.put(source, count + 1);
                selected.add(offer);
            } else {
                overflow.add(offer);
            }
        }
        selected.addAll(overflow);
        return List.copyOf(selected);
    }

    /** Slices the diversified stream to {@code [offset, offset + limit)}; out-of-range requests return empty. */
    public List<OfferSummary> page(List<OfferSummary> diversified, int offset, int limit) {
        if (diversified == null || diversified.isEmpty() || limit <= 0) {
            return List.of();
        }
        int from = Math.max(offset, 0);
        if (from >= diversified.size()) {
            return List.of();
        }
        int to = (int) Math.min((long) from + (long) limit, diversified.size());
        return List.copyOf(diversified.subList(from, to));
    }

    /** Per-source cap in the first diversity pass: at least 1 and at least a third of the requested page size. */
    public static int sourceQuota(int limit) {
        return Math.max(1, (int) Math.ceil(limit / 3.0));
    }

    /**
     * The identity used to deduplicate the same real-world offer across sources: the repository-supplied dedupe key
     * when present, otherwise a source-and-offer-id key.
     */
    public static String servingDedupeKey(OfferSummary offer) {
        String key = offer.dedupeKey();
        if (key != null && !key.isBlank()) {
            return key.trim();
        }
        return "source:" + offer.sourceId() + ":id:" + offer.id();
    }

    private static int tier(OfferSummary offer) {
        OfferMatch match = offer.match();
        String method = match == null ? null : match.method();
        if ("BRANCH".equals(method)) {
            return TIER_BRANCH;
        }
        if ("CITY".equals(method)) {
            return TIER_CITY;
        }
        if ("BRAND".equals(method)) {
            return TIER_BRAND;
        }
        if ("PRODUCT_EXACT".equals(method)) {
            return TIER_PRODUCT_EXACT;
        }
        if ("WEBSITE".equals(method)) {
            return TIER_WEBSITE;
        }
        if ("PRODUCT_CATEGORY".equals(method)) {
            return TIER_PRODUCT_CATEGORY;
        }
        if (match == null) {
            if (offer.branchId() != null && offer.distanceMetres() != null && offer.channel() != OfferChannel.ONLINE) {
                return TIER_BRANCH;
            }
            if (offer.cityKey() != null && offer.branchId() == null) {
                return TIER_CITY;
            }
        }
        if ((match == null || match.anchor() == null) && offer.channel() == OfferChannel.ONLINE) {
            return TIER_UNANCHORED_ONLINE;
        }
        return TIER_UNMATCHED;
    }

    private static int textRelevance(OfferSummary offer, String term) {
        if (term == null) {
            return 0;
        }
        if (
            term.equals(normalize(offer.merchantNameEn())) ||
            term.equals(normalize(offer.merchantNameAr())) ||
            term.equals(normalize(offer.brandKey()))
        ) {
            return 0;
        }
        if (contains(offer.titleEn(), term) || contains(offer.titleAr(), term)) {
            return 1;
        }
        if (contains(offer.summaryEn(), term) || contains(offer.summaryAr(), term)) {
            return 2;
        }
        return 3;
    }

    private static int freshnessBucket(OfferSummary offer, Instant now) {
        Instant observed = offer.lastObservedAt() != null ? offer.lastObservedAt() : offer.lastVerifiedAt();
        if (observed == null) {
            return 3;
        }
        Duration age = Duration.between(observed, now);
        if (age.compareTo(ONE_DAY) <= 0) {
            return 0;
        }
        if (age.compareTo(THREE_DAYS) <= 0) {
            return 1;
        }
        if (age.compareTo(SEVEN_DAYS) <= 0) {
            return 2;
        }
        return 3;
    }

    private static boolean contains(String text, String term) {
        return !normalize(text).isEmpty() && normalize(text).contains(term);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String sourceKey(OfferSummary offer) {
        String source = offer.sourceId();
        return source == null || source.isBlank() ? "" : source;
    }
}
