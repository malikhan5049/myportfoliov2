package com.okta.developer.mfg.service.weekend;

import com.okta.developer.mfg.repository.OfferSummary;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Stacking rules for offers grouped by the same weekend category, merchant and branch (branch optional).
 *
 * <p>Default: at most one offer per stop. Stacking is allowed only when the offers' own terms text (title, summary or
 * eligibility text, English or Arabic) explicitly allows it via keywords such as {@code stack}, {@code stackable},
 * {@code combine}, {@code combinable}, {@code قابل للجمع}, {@code يجمع} or {@code جمع العروض}, and does not contain an
 * explicit denial such as {@code cannot be combined}, {@code not stackable} or {@code غير قابل للجمع}.
 *
 * <p>Decision codes:
 * <ul>
 *   <li>{@code SINGLE_OFFER} - only one offer exists in the group; {@code stackable=false}, note null.</li>
 *   <li>{@code CANNOT_COMBINE_BEST_SINGLE} - multiple offers but fewer than two explicitly allow stacking; only the
 *       better single saving is kept and the note {@code "Cannot combine — best single saving shown"} is emitted.</li>
 *   <li>{@code CAN_COMBINE} - at least two offers explicitly allow stacking; their savings are summed (capped at the
 *       primary offer's known cost when present), {@code stackable=true}, and {@code stackedOfferKeys} lists the
 *       additional combined offer keys excluding the primary.</li>
 * </ul>
 */
public final class StackingPolicy {

    public static final String CODE_SINGLE_OFFER = "SINGLE_OFFER";
    public static final String CODE_CANNOT_COMBINE_BEST_SINGLE = "CANNOT_COMBINE_BEST_SINGLE";
    public static final String CODE_CAN_COMBINE = "CAN_COMBINE";

    public static final String NOTE_CANNOT_COMBINE = "Cannot combine — best single saving shown";
    public static final String NOTE_CAN_COMBINE = "Offers can be combined";

    private static final List<String> ALLOW_KEYWORDS = List.of(
        "stack",
        "stackable",
        "stacking",
        "combine",
        "combinable",
        "combined",
        "قابل للجمع",
        "قابلة للجمع",
        "يجمع",
        "جمع العروض",
        "قابل للدمج"
    );

    private static final List<String> DENIAL_KEYWORDS = List.of(
        "cannot be combined",
        "cannot combine",
        "can't be combined",
        "can't combine",
        "may not be combined",
        "not combinable",
        "non combinable",
        "non-combinable",
        "not stackable",
        "non-stackable",
        "cannot be stacked",
        "cannot stack",
        "no stacking",
        "no stack",
        "غير قابل للجمع",
        "غير قابلة للجمع",
        "لا يجمع",
        "لا يمكن الجمع",
        "لا يمكن دمجها"
    );

    private StackingPolicy() {}

    public static final Comparator<WeekendCandidate> BEST_ORDER = Comparator
        .<WeekendCandidate, BigDecimal>comparing(WeekendCandidate::estimatedSaving, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparing(WeekendCandidate::distanceFromUserMetres, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(candidate -> candidate.offer().id(), Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(candidate -> candidate.offer().offerKey(), Comparator.nullsLast(Comparator.naturalOrder()));

    public record StackingDecision(
        WeekendCandidate primary,
        List<WeekendCandidate> combined,
        BigDecimal estimatedCost,
        BigDecimal estimatedSaving,
        String currency,
        boolean expiresDuringWindow,
        boolean stackable,
        String stackingNote,
        String stackingNoteCode,
        List<String> stackedOfferKeys
    ) {}

    public static StackingDecision decide(List<WeekendCandidate> group) {
        if (group == null || group.isEmpty()) {
            throw new IllegalArgumentException("group must not be empty");
        }
        List<WeekendCandidate> sorted = new ArrayList<>(group);
        sorted.sort(BEST_ORDER);
        if (sorted.size() == 1) {
            WeekendCandidate only = sorted.get(0);
            return new StackingDecision(
                only,
                List.of(only),
                only.estimatedCost(),
                only.estimatedSaving(),
                only.currency(),
                only.expiresDuringWindow(),
                false,
                null,
                CODE_SINGLE_OFFER,
                List.of()
            );
        }
        List<WeekendCandidate> stackable = sorted.stream().filter(StackingPolicy::explicitlyAllowsStacking).toList();
        if (stackable.size() >= 2) {
            WeekendCandidate primary = stackable.get(0);
            BigDecimal saving = null;
            for (WeekendCandidate candidate : stackable) {
                if (candidate.estimatedSaving() != null) {
                    saving = saving == null ? candidate.estimatedSaving() : saving.add(candidate.estimatedSaving());
                }
            }
            BigDecimal cost = primary.estimatedCost();
            if (saving != null && cost != null && saving.compareTo(cost) > 0) {
                saving = cost;
            }
            String primaryKey = primary.offer().offerKey();
            List<String> extraKeys = stackable
                .stream()
                .map(candidate -> candidate.offer().offerKey())
                .filter(key -> key != null && !key.isBlank() && !key.equals(primaryKey))
                .distinct()
                .sorted()
                .toList();
            String currency = commonCurrency(primary, stackable);
            boolean expires = stackable.stream().anyMatch(WeekendCandidate::expiresDuringWindow);
            return new StackingDecision(
                primary,
                List.copyOf(stackable),
                cost,
                saving,
                currency,
                expires,
                true,
                NOTE_CAN_COMBINE,
                CODE_CAN_COMBINE,
                extraKeys
            );
        }
        WeekendCandidate best = sorted.get(0);
        return new StackingDecision(
            best,
            List.of(best),
            best.estimatedCost(),
            best.estimatedSaving(),
            best.currency(),
            best.expiresDuringWindow(),
            false,
            NOTE_CANNOT_COMBINE,
            CODE_CANNOT_COMBINE_BEST_SINGLE,
            List.of()
        );
    }

    /** Whether the offer's own terms text explicitly allows stacking (denial phrases win over allow keywords). */
    public static boolean explicitlyAllowsStacking(WeekendCandidate candidate) {
        if (candidate == null || candidate.offer() == null) {
            return false;
        }
        OfferSummary offer = candidate.offer();
        String text = normalizeText(
            offer.titleEn(),
            offer.titleAr(),
            offer.summaryEn(),
            offer.summaryAr(),
            offer.eligibilityTextEn(),
            offer.eligibilityTextAr()
        );
        if (text.isEmpty()) {
            return false;
        }
        for (String denial : DENIAL_KEYWORDS) {
            if (text.contains(denial)) {
                return false;
            }
        }
        for (String allow : ALLOW_KEYWORDS) {
            if (text.contains(allow)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeText(String... parts) {
        return Arrays.stream(parts)
            .filter(Objects::nonNull)
            .map(part -> part.toLowerCase(Locale.ROOT))
            .collect(Collectors.joining(" "))
            .replaceAll("\\s+", " ")
            .trim();
    }

    private static String commonCurrency(WeekendCandidate primary, List<WeekendCandidate> stackable) {
        if (primary.currency() != null && !primary.currency().isBlank()) {
            return primary.currency();
        }
        Set<String> currencies = new LinkedHashSet<>();
        for (WeekendCandidate candidate : stackable) {
            if (candidate.currency() != null && !candidate.currency().isBlank()) {
                currencies.add(candidate.currency());
            }
        }
        return currencies.size() == 1 ? currencies.iterator().next() : null;
    }
}
