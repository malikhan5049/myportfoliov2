package com.okta.developer.mfg.service.timing;

import static com.okta.developer.mfg.service.timing.TimingAnswer.BUY_NOW;
import static com.okta.developer.mfg.service.timing.TimingAnswer.UNKNOWN;
import static com.okta.developer.mfg.service.timing.TimingAnswer.WAIT_UNTIL;
import static com.okta.developer.mfg.service.timing.TimingReasonCode.NO_SIGNAL;
import static com.okta.developer.mfg.service.timing.TimingReasonCode.OFFER_WINDOW_CURRENT;
import static com.okta.developer.mfg.service.timing.TimingReasonCode.OFFER_WINDOW_NEXT;
import static com.okta.developer.mfg.service.timing.TimingReasonCode.SALE_SEASON_ACTIVE;
import static com.okta.developer.mfg.service.timing.TimingReasonCode.SALE_SEASON_UPCOMING;
import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.repository.OfferWindowView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class TimingRulesTest {

    private static final Long OFFER_ID = 42L;
    // 2026-12-25T09:00:00Z is Friday 12:00 in Asia/Riyadh.
    private static final Instant NOW = Instant.parse("2026-12-25T09:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

    private final TimingRules rules = new TimingRules();

    @Test
    void active_sourced_season_returns_buy_now_with_season_fields() {
        List<SaleSeason> seasons = List.of(
            season(
                "winter-sale",
                "Winter Sale",
                "Winter Sale AR",
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 31),
                "KSA",
                OfferConfidence.HIGH,
                "https://example.test/seasons/winter"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), seasons, NOW);

        assertThat(result).isEqualTo(
            new TimingAnswerView(
                OFFER_ID,
                BUY_NOW,
                null,
                SALE_SEASON_ACTIVE,
                "winter-sale",
                "Winter Sale",
                "Winter Sale AR",
                OfferConfidence.HIGH,
                TODAY
            )
        );
    }

    @Test
    void upcoming_sourced_season_returns_wait_until_start_date_and_season_confidence() {
        List<SaleSeason> seasons = List.of(
            season(
                "ramadan-2027",
                "Ramadan",
                "Ramadan AR",
                LocalDate.of(2027, 2, 8),
                LocalDate.of(2027, 3, 8),
                "KSA",
                OfferConfidence.MEDIUM,
                "https://example.test/seasons/ramadan"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), seasons, NOW);

        assertThat(result).isEqualTo(
            new TimingAnswerView(
                OFFER_ID,
                WAIT_UNTIL,
                LocalDate.of(2027, 2, 8),
                SALE_SEASON_UPCOMING,
                "ramadan-2027",
                "Ramadan",
                "Ramadan AR",
                OfferConfidence.MEDIUM,
                TODAY
            )
        );
    }

    @Test
    void upcoming_unsourced_season_only_is_unknown() {
        List<SaleSeason> seasons = List.of(
            season(
                "unsourced-upcoming",
                "Unsourced",
                "Unsourced AR",
                LocalDate.of(2027, 2, 8),
                LocalDate.of(2027, 3, 8),
                "KSA",
                OfferConfidence.MEDIUM,
                ""
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), seasons, NOW);

        assertThat(result).isEqualTo(unknown(TODAY));
    }

    @Test
    void whitespace_only_source_url_season_is_ignored() {
        List<SaleSeason> seasons = List.of(
            season(
                "blank-source",
                "Blank Source",
                "Blank Source AR",
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 31),
                "KSA",
                OfferConfidence.HIGH,
                "   "
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), seasons, NOW);

        assertThat(result).isEqualTo(unknown(TODAY));
    }

    @Test
    void active_window_returns_offer_window_current_with_high_confidence() {
        List<OfferWindowView> windows = List.of(
            new OfferWindowView(
                1L,
                LocalDate.of(2026, 12, 25),
                LocalDate.of(2026, 12, 25),
                "FRI",
                LocalTime.of(9, 0),
                LocalTime.of(17, 0),
                "Asia/Riyadh"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), NOW);

        assertThat(result).isEqualTo(windowAnswer(BUY_NOW, null, OFFER_WINDOW_CURRENT, TODAY));
    }

    @Test
    void future_weekday_window_returns_wait_until_next_monday() {
        List<OfferWindowView> windows = List.of(
            new OfferWindowView(
                1L,
                LocalDate.of(2026, 12, 25),
                LocalDate.of(2027, 1, 31),
                "MON",
                LocalTime.of(10, 0),
                LocalTime.of(12, 0),
                "Asia/Riyadh"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), NOW);

        assertThat(result).isEqualTo(windowAnswer(WAIT_UNTIL, LocalDate.of(2026, 12, 28), OFFER_WINDOW_NEXT, TODAY));
    }

    @Test
    void same_day_later_start_returns_today_as_wait_until() {
        List<OfferWindowView> windows = List.of(
            new OfferWindowView(
                1L,
                LocalDate.of(2026, 12, 25),
                LocalDate.of(2026, 12, 25),
                "FRI",
                LocalTime.of(14, 0),
                LocalTime.of(16, 0),
                "Asia/Riyadh"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), NOW);

        assertThat(result).isEqualTo(windowAnswer(WAIT_UNTIL, TODAY, OFFER_WINDOW_NEXT, TODAY));
    }

    @Test
    void window_at_local_end_boundary_is_not_active() {
        List<OfferWindowView> windows = List.of(
            new OfferWindowView(
                1L,
                LocalDate.of(2026, 12, 25),
                LocalDate.of(2026, 12, 25),
                "FRI",
                LocalTime.of(9, 0),
                LocalTime.of(12, 0),
                "Asia/Riyadh"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), NOW);

        assertThat(result).isEqualTo(unknown(TODAY));
    }

    @Test
    void no_windows_and_no_seasons_is_unknown() {
        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), List.of(), NOW);

        assertThat(result).isEqualTo(unknown(TODAY));
    }

    @Test
    void unsourced_upcoming_season_plus_future_window_uses_window_recurrence() {
        List<SaleSeason> seasons = List.of(
            season(
                "unsourced-upcoming",
                "Unsourced Ramadan",
                "Unsourced Ramadan AR",
                LocalDate.of(2027, 2, 8),
                LocalDate.of(2027, 3, 8),
                "KSA",
                OfferConfidence.MEDIUM,
                ""
            )
        );
        List<OfferWindowView> windows = List.of(
            new OfferWindowView(
                1L,
                LocalDate.of(2026, 12, 25),
                LocalDate.of(2027, 1, 31),
                "MON",
                LocalTime.of(10, 0),
                LocalTime.of(12, 0),
                "Asia/Riyadh"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, seasons, NOW);

        assertThat(result).isEqualTo(windowAnswer(WAIT_UNTIL, LocalDate.of(2026, 12, 28), OFFER_WINDOW_NEXT, TODAY));
    }

    @Test
    void riyadh_day_boundary_sets_evaluated_on_to_next_day_and_window_is_active() {
        Instant now = Instant.parse("2026-12-31T21:30:00Z");
        LocalDate nextDay = LocalDate.of(2027, 1, 1);
        List<OfferWindowView> windows = List.of(
            new OfferWindowView(1L, nextDay, nextDay, "FRI", LocalTime.MIDNIGHT, LocalTime.of(2, 0), "Asia/Riyadh")
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), now);

        assertThat(result).isEqualTo(windowAnswer(BUY_NOW, null, OFFER_WINDOW_CURRENT, nextDay));
    }

    @Test
    void ksa_region_matches_any_branch_city() {
        List<SaleSeason> seasons = List.of(
            season(
                "national-sale",
                "National Sale",
                "National Sale AR",
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 31),
                "KSA",
                OfferConfidence.HIGH,
                "https://example.test/seasons/national"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Jeddah", List.of(), seasons, NOW);

        assertThat(result.answer()).isEqualTo(BUY_NOW);
        assertThat(result.reasonCode()).isEqualTo(SALE_SEASON_ACTIVE);
        assertThat(result.seasonKey()).isEqualTo("national-sale");
        assertThat(result.confidence()).isEqualTo(OfferConfidence.HIGH);
    }

    @Test
    void blank_region_matches_any_branch_city() {
        List<SaleSeason> seasons = List.of(
            season(
                "blank-region",
                "Blank Region",
                "Blank Region AR",
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 31),
                "  ",
                OfferConfidence.HIGH,
                "https://example.test/seasons/blank-region"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Dammam", List.of(), seasons, NOW);

        assertThat(result.answer()).isEqualTo(BUY_NOW);
        assertThat(result.reasonCode()).isEqualTo(SALE_SEASON_ACTIVE);
        assertThat(result.seasonKey()).isEqualTo("blank-region");
    }

    @Test
    void region_matching_branch_city_case_insensitively_matches() {
        List<SaleSeason> seasons = List.of(
            season(
                "riyadh-sale",
                "Riyadh Sale",
                "Riyadh Sale AR",
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 31),
                "riyadh",
                OfferConfidence.HIGH,
                "https://example.test/seasons/riyadh"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), seasons, NOW);

        assertThat(result.answer()).isEqualTo(BUY_NOW);
        assertThat(result.reasonCode()).isEqualTo(SALE_SEASON_ACTIVE);
        assertThat(result.seasonKey()).isEqualTo("riyadh-sale");
    }

    @Test
    void other_region_season_is_ignored() {
        List<SaleSeason> seasons = List.of(
            season(
                "dubai-sale",
                "Dubai Sale",
                "Dubai Sale AR",
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 31),
                "Dubai",
                OfferConfidence.HIGH,
                "https://example.test/seasons/dubai"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), seasons, NOW);

        assertThat(result).isEqualTo(unknown(TODAY));
    }

    @Test
    void active_season_with_earliest_start_date_wins() {
        List<SaleSeason> seasons = List.of(
            season(
                "later-start",
                "Later Start",
                "Later Start AR",
                LocalDate.of(2026, 12, 24),
                LocalDate.of(2026, 12, 31),
                "KSA",
                OfferConfidence.LOW,
                "https://example.test/seasons/later"
            ),
            season(
                "earlier-start",
                "Earlier Start",
                "Earlier Start AR",
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 31),
                "KSA",
                OfferConfidence.HIGH,
                "https://example.test/seasons/earlier"
            )
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), seasons, NOW);

        assertThat(result.seasonKey()).isEqualTo("earlier-start");
        assertThat(result.confidence()).isEqualTo(OfferConfidence.HIGH);
        assertThat(result.reasonCode()).isEqualTo(SALE_SEASON_ACTIVE);
    }

    @Test
    void blank_and_invalid_timezones_fall_back_to_asia_riyadh() {
        for (String timezone : Arrays.asList(null, "   ", "Not/AZone")) {
            List<OfferWindowView> windows = List.of(
                new OfferWindowView(1L, TODAY, TODAY, "FRI", LocalTime.of(9, 0), LocalTime.of(17, 0), timezone)
            );

            TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), NOW);

            assertThat(result)
                .as("timezone %s must fall back to Asia/Riyadh", timezone)
                .isEqualTo(windowAnswer(BUY_NOW, null, OFFER_WINDOW_CURRENT, TODAY));
        }
    }

    @Test
    void null_window_bounds_and_null_times_mean_unbounded_active_window() {
        List<OfferWindowView> windows = List.of(new OfferWindowView(1L, null, null, null, null, null, null));

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), NOW);

        assertThat(result).isEqualTo(windowAnswer(BUY_NOW, null, OFFER_WINDOW_CURRENT, TODAY));
    }

    @Test
    void window_with_end_time_not_after_start_time_never_matches() {
        List<OfferWindowView> windows = List.of(
            new OfferWindowView(1L, TODAY, TODAY, "FRI", LocalTime.of(9, 0), LocalTime.of(9, 0), "Asia/Riyadh")
        );

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", windows, List.of(), NOW);

        assertThat(result).isEqualTo(unknown(TODAY));
    }

    @Test
    void evaluated_on_uses_riyadh_zone_for_boundary() {
        Instant afterRiyadhMidnight = Instant.parse("2026-12-25T21:00:00Z");

        TimingAnswerView result = rules.answer(OFFER_ID, "Riyadh", List.of(), List.of(), afterRiyadhMidnight);

        assertThat(result.evaluatedOn()).isEqualTo(LocalDate.of(2026, 12, 26));
        assertThat(result.evaluatedOn()).isNotEqualTo(LocalDate.ofInstant(afterRiyadhMidnight, ZoneId.of("UTC")));
    }

    private static SaleSeason season(
        String key,
        String nameEn,
        String nameAr,
        LocalDate startDate,
        LocalDate endDate,
        String region,
        OfferConfidence confidence,
        String sourceUrl
    ) {
        return new SaleSeason()
            .key(key)
            .nameEn(nameEn)
            .nameAr(nameAr)
            .startDate(startDate)
            .endDate(endDate)
            .region(region)
            .confidence(confidence)
            .sourceUrl(sourceUrl);
    }

    private static TimingAnswerView unknown(LocalDate evaluatedOn) {
        return new TimingAnswerView(OFFER_ID, UNKNOWN, null, NO_SIGNAL, null, null, null, OfferConfidence.LOW, evaluatedOn);
    }

    private static TimingAnswerView windowAnswer(
        TimingAnswer answer,
        LocalDate waitUntil,
        TimingReasonCode reasonCode,
        LocalDate evaluatedOn
    ) {
        return new TimingAnswerView(
            OFFER_ID,
            answer,
            waitUntil,
            reasonCode,
            null,
            null,
            null,
            answer == UNKNOWN ? OfferConfidence.LOW : OfferConfidence.HIGH,
            evaluatedOn
        );
    }
}
