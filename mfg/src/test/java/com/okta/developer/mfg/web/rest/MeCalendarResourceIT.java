package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import com.okta.developer.mfg.Fixtures;
import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.TestDataCleaner;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.domain.enumeration.DatasetTier;
import com.okta.developer.mfg.domain.enumeration.EligibilityKind;
import com.okta.developer.mfg.domain.enumeration.OfferCategory;
import com.okta.developer.mfg.domain.enumeration.OfferChannel;
import com.okta.developer.mfg.domain.enumeration.OfferCondition;
import com.okta.developer.mfg.domain.enumeration.OfferConfidence;
import com.okta.developer.mfg.domain.enumeration.OfferStatus;
import com.okta.developer.mfg.repository.IdentityRepository;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.service.identity.IdentityKeys;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.web.reactive.server.WebTestClient;

@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class MeCalendarResourceIT {

    private static final ZoneId RIYADH = ZoneId.of("Asia/Riyadh");
    private static final Configuration JSON = Configuration.defaultConfiguration().addOptions(Option.SUPPRESS_EXCEPTIONS);
    private static final double CENTER_LAT = 24.70;
    private static final double CENTER_LON = 46.70;

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    DatabaseClient db;

    @Autowired
    IdentityRepository identityRepository;

    @Autowired
    TestDataCleaner cleaner;

    @Autowired
    SaleSeasonRepository saleSeasons;

    private YearMonth month;
    private LocalDate monthStart;
    private LocalDate monthEnd;
    private Long merchantId;
    private Long nearBranchId;
    private Long farBranchId;
    private LocalDateTime recentVerifiedAt;

    @BeforeEach
    void seed() {
        cleaner.purgeAll().block();
        month = YearMonth.now(RIYADH);
        monthStart = month.atDay(1);
        monthEnd = month.atEndOfMonth();
        recentVerifiedAt = LocalDateTime.now(ZoneOffset.UTC).minusHours(1);
        merchantId = Fixtures.insertMerchant(
            db,
            "calendar-probe-merchant",
            "Calendar Probe Merchant",
            "Calendar Probe AR",
            "DINING",
            null,
            null,
            null,
            null
        );
        nearBranchId = Fixtures.insertBranch(db, merchantId, "Riyadh", "10 Calendar St", null, null, CENTER_LAT, CENTER_LON);
        // ~80 km east of the centre, beyond the 50 km maximum radius.
        farBranchId = Fixtures.insertBranch(db, merchantId, "Riyadh", "90 Far St", null, null, CENTER_LAT, 47.50);
    }

    @AfterEach
    void purge() {
        cleaner.purgeAll().block();
    }

    @Test
    void anon_cookie_calendar_returns_overlapping_seasons_offers_with_occurrences_and_timing_and_only_own_occasions() {
        String token = "calendar-own-token";
        String otherToken = "calendar-other-token";
        activateAnon(token);
        activateAnon(otherToken);
        saveSeason("cal-season-contained", monthStart, monthEnd, "https://example.test/seasons/cal-contained");
        saveSeason("cal-season-tail", monthEnd, month.plusMonths(1).atDay(5), "https://example.test/seasons/cal-tail");
        saveSeason("cal-season-next", month.plusMonths(1).atDay(1), month.plusMonths(2).atDay(1), "https://example.test/seasons/cal-next");
        Long offerId = insertCalendarOffer("cal-main-offer");
        insertOccasion(token, "Own occasion", monthStart.plusDays(3));
        insertOccasion(otherToken, "Other occasion", monthStart.plusDays(4));

        String body = calendarFor(token);

        assertThat(string(body, "$.month")).isEqualTo(month.toString());
        assertThat(textList(body, "$.seasons[*].key")).containsExactly("cal-season-contained", "cal-season-tail");
        assertThat(string(body, "$.seasons[0].nameEn")).isEqualTo("cal-season-contained EN");
        assertThat(string(body, "$.seasons[0].nameAr")).isEqualTo("cal-season-contained AR");
        assertThat(string(body, "$.seasons[0].startDate")).isEqualTo(monthStart.toString());
        assertThat(string(body, "$.seasons[0].endDate")).isEqualTo(monthEnd.toString());
        assertThat(string(body, "$.seasons[0].region")).isEqualTo("KSA");
        assertThat(string(body, "$.seasons[0].confidence")).isEqualTo("HIGH");
        assertThat(string(body, "$.seasons[0].sourceUrl")).isEqualTo("https://example.test/seasons/cal-contained");

        assertThat(textList(body, "$.offers[*].offerKey")).containsExactly("cal-main-offer");
        assertThat(list(body, "$.offers")).hasSize(1);
        assertThat(((Number) read(body, "$.offers[0].id")).longValue()).isEqualTo(offerId);
        assertThat(string(body, "$.offers[0].titleEn")).isEqualTo("Calendar cal-main-offer");
        assertThat(string(body, "$.offers[0].merchantNameEn")).isEqualTo("Calendar Probe Merchant");
        assertThat(string(body, "$.offers[0].branchCity")).isEqualTo("Riyadh");
        int dayCount = monthEnd.getDayOfMonth();
        assertThat(list(body, "$.offers[0].occurrences")).hasSize(dayCount);
        assertThat(string(body, "$.offers[0].occurrences[0].date")).isEqualTo(monthStart.toString());
        assertThat(string(body, "$.offers[0].occurrences[" + (dayCount - 1) + "].date")).isEqualTo(monthEnd.toString());
        assertThat(read(body, "$.offers[0].occurrences[0].startTime")).isNull();
        assertThat(string(body, "$.offers[0].timing.answer")).isEqualTo("BUY_NOW");
        assertThat(string(body, "$.offers[0].timing.reasonCode")).isEqualTo("SALE_SEASON_ACTIVE");
        assertThat(string(body, "$.offers[0].timing.seasonKey")).isEqualTo("cal-season-contained");
        assertThat(string(body, "$.offers[0].timing.evaluatedOn")).isEqualTo(LocalDate.now(RIYADH).toString());

        assertThat(list(body, "$.occasions")).hasSize(1);
        assertThat(string(body, "$.occasions[0].title")).isEqualTo("Own occasion");
        assertThat(string(body, "$.occasions[0].date")).isEqualTo(monthStart.plusDays(3).toString());

        String otherBody = calendarFor(otherToken);
        assertThat(textList(otherBody, "$.occasions[*].title")).containsExactly("Other occasion");
    }

    @Test
    void occasions_are_ordered_by_date_then_id() {
        String token = "calendar-occasion-order-token";
        activateAnon(token);

        // Inserted out of date order, with two occasions sharing a date to pin the id tie-break.
        insertOccasion(token, "Later occasion", monthStart.plusDays(9));
        insertOccasion(token, "Same day first", monthStart.plusDays(2));
        insertOccasion(token, "Same day second", monthStart.plusDays(2));
        insertOccasion(token, "Earlier occasion", monthStart.plusDays(1));

        String body = calendarFor(token);

        assertThat(textList(body, "$.occasions[*].title")).containsExactly(
            "Earlier occasion",
            "Same day first",
            "Same day second",
            "Later occasion"
        );
    }

    @Test
    void recurring_weekday_and_dated_and_boundary_windows_expand_without_leak_and_overlaps_are_deduplicated() {
        String token = "calendar-windows-token";
        activateAnon(token);

        // Recurring Monday 10:00-12:00 window spanning the whole month.
        Long weekly = insertActiveOffer("cal-weekly");
        Fixtures.insertWindow(
            db,
            weekly,
            monthStart.atStartOfDay(),
            month.plusMonths(1).atDay(4).atStartOfDay(),
            "MON",
            LocalTime.of(10, 0),
            LocalTime.of(12, 0),
            "Asia/Riyadh"
        );

        // Dated window: 3rd to 5th inclusive.
        Long dated = insertActiveOffer("cal-dated");
        Fixtures.insertWindow(
            db,
            dated,
            monthStart.plusDays(2).atStartOfDay(),
            monthStart.plusDays(4).atTime(23, 59, 59),
            null,
            null,
            null,
            "Asia/Riyadh"
        );

        // Boundary window: starts in the previous month and ends in the next month; clamped to this month.
        Long boundary = insertActiveOffer("cal-boundary");
        Fixtures.insertWindow(
            db,
            boundary,
            month.minusMonths(1).atDay(20).atStartOfDay(),
            month.plusMonths(1).atDay(10).atStartOfDay(),
            null,
            null,
            null,
            "Asia/Riyadh"
        );

        // Window entirely in the next month: offer must not appear in this month.
        Long nextMonth = insertActiveOffer("cal-next-month");
        Fixtures.insertWindow(
            db,
            nextMonth,
            month.plusMonths(1).atDay(1).atStartOfDay(),
            month.plusMonths(1).atDay(5).atStartOfDay(),
            null,
            null,
            null,
            "Asia/Riyadh"
        );

        // Two overlapping windows on the same offer: day 12 appears in both and must be de-duplicated.
        Long overlap = insertActiveOffer("cal-overlap");
        Fixtures.insertWindow(
            db,
            overlap,
            monthStart.plusDays(9).atStartOfDay(),
            monthStart.plusDays(11).atTime(23, 59, 59),
            null,
            LocalTime.of(9, 0),
            LocalTime.of(18, 0),
            "Asia/Riyadh"
        );
        Fixtures.insertWindow(
            db,
            overlap,
            monthStart.plusDays(11).atStartOfDay(),
            monthStart.plusDays(13).atTime(23, 59, 59),
            null,
            LocalTime.of(9, 0),
            LocalTime.of(18, 0),
            "Asia/Riyadh"
        );

        String body = calendarFor(token);

        assertThat(textList(body, "$.offers[*].offerKey")).containsExactly("cal-weekly", "cal-dated", "cal-boundary", "cal-overlap");

        List<String> expectedMondays = new ArrayList<>();
        for (LocalDate date = monthStart; !date.isAfter(monthEnd); date = date.plusDays(1)) {
            if (date.getDayOfWeek() == DayOfWeek.MONDAY) {
                expectedMondays.add(date.toString());
            }
        }
        int w = offerIndex(body, "cal-weekly");
        assertThat(textList(body, "$.offers[" + w + "].occurrences[*].date")).containsExactlyElementsOf(expectedMondays);
        assertThat(textList(body, "$.offers[" + w + "].occurrences[*].startTime"))
            .hasSize(expectedMondays.size())
            .containsOnly("10:00:00");
        assertThat(textList(body, "$.offers[" + w + "].occurrences[*].endTime"))
            .hasSize(expectedMondays.size())
            .containsOnly("12:00:00");

        int d = offerIndex(body, "cal-dated");
        assertThat(textList(body, "$.offers[" + d + "].occurrences[*].date")).containsExactly(
            monthStart.plusDays(2).toString(),
            monthStart.plusDays(3).toString(),
            monthStart.plusDays(4).toString()
        );
        assertThat(read(body, "$.offers[" + d + "].occurrences[0].startTime")).isNull();
        assertThat(read(body, "$.offers[" + d + "].occurrences[0].endTime")).isNull();

        int b = offerIndex(body, "cal-boundary");
        List<String> boundaryDates = textList(body, "$.offers[" + b + "].occurrences[*].date");
        assertThat(boundaryDates).hasSize(monthEnd.getDayOfMonth());
        assertThat(boundaryDates.getFirst()).isEqualTo(monthStart.toString());
        assertThat(boundaryDates.getLast()).isEqualTo(monthEnd.toString());
        assertThat(boundaryDates).allSatisfy(date -> assertThat(YearMonth.from(LocalDate.parse(date))).isEqualTo(month));

        assertThat(textList(body, "$.offers[*].offerKey")).doesNotContain("cal-next-month");

        int o = offerIndex(body, "cal-overlap");
        assertThat(textList(body, "$.offers[*].offerKey").stream().filter("cal-overlap"::equals).count()).isEqualTo(1);
        assertThat(textList(body, "$.offers[" + o + "].occurrences[*].date")).containsExactly(
            monthStart.plusDays(9).toString(),
            monthStart.plusDays(10).toString(),
            monthStart.plusDays(11).toString(),
            monthStart.plusDays(12).toString(),
            monthStart.plusDays(13).toString()
        );
        assertThat(textList(body, "$.offers[" + o + "].occurrences[*].startTime"))
            .hasSize(5)
            .containsOnly("09:00:00");
        assertThat(textList(body, "$.offers[" + o + "].occurrences[*].endTime"))
            .hasSize(5)
            .containsOnly("18:00:00");
    }

    @Test
    void radius_filters_and_servability_exclusions_and_online_is_included_once() {
        String token = "calendar-filter-token";
        activateAnon(token);

        insertCalendarOffer("cal-near");
        Long far = insertOffer("cal-far", OfferStatus.ACTIVE, DatasetTier.CORE, OfferChannel.IN_STORE, recentVerifiedAt, farBranchId);
        fullMonthWindow(far);
        Long stale = insertOffer(
            "cal-stale",
            OfferStatus.ACTIVE,
            DatasetTier.CORE,
            OfferChannel.IN_STORE,
            LocalDateTime.now(ZoneOffset.UTC).minusDays(4000),
            nearBranchId
        );
        fullMonthWindow(stale);
        Long withdrawn = insertOffer(
            "cal-withdrawn",
            OfferStatus.WITHDRAWN,
            DatasetTier.CORE,
            OfferChannel.IN_STORE,
            recentVerifiedAt,
            nearBranchId
        );
        fullMonthWindow(withdrawn);
        Long background = insertOffer(
            "cal-background",
            OfferStatus.ACTIVE,
            DatasetTier.BACKGROUND,
            OfferChannel.IN_STORE,
            recentVerifiedAt,
            nearBranchId
        );
        fullMonthWindow(background);
        Long online = insertOffer("cal-online", OfferStatus.ACTIVE, DatasetTier.CORE, OfferChannel.ONLINE, recentVerifiedAt, null);
        fullMonthWindow(online);

        String body = calendarFor(token);

        assertThat(textList(body, "$.offers[*].offerKey")).containsExactly("cal-near", "cal-online");
        int near = offerIndex(body, "cal-near");
        assertThat(((Number) read(body, "$.offers[" + near + "].distanceMetres")).doubleValue()).isLessThan(1.0);
        int on = offerIndex(body, "cal-online");
        assertThat(read(body, "$.offers[" + on + "].distanceMetres")).isNull();
        assertThat(read(body, "$.offers[" + on + "].branchId")).isNull();
        assertThat(string(body, "$.offers[" + on + "].channel")).isEqualTo("ONLINE");
        assertThat(list(body, "$.offers[" + on + "].occurrences")).hasSize(monthEnd.getDayOfMonth());
    }

    @Test
    void user_card_filtering_keeps_none_and_unruled_and_matching_cards_but_excludes_other_cards() {
        String token = "calendar-card-token";
        String noCardsToken = "calendar-nocards-token";
        activateAnon(token);
        activateAnon(noCardsToken);
        Long cardA = Fixtures.insertCardProduct(db, "STC Bank", "Calendar Platinum", "Visa", "CREDIT", "PLATINUM", null);
        Long cardB = Fixtures.insertCardProduct(db, "Al Rajhi Bank", "Calendar Signature", "Mada", "CREDIT", "SIGNATURE", null);
        db.sql("INSERT INTO user_card (user_key, label, card_product_id) VALUES (:userKey, 'Mine', :cardProductId)")
            .bind("userKey", "anon:" + token)
            .bind("cardProductId", cardA)
            .fetch()
            .rowsUpdated()
            .block();

        insertCalendarOffer("cal-card-unruled");
        Long none = insertCalendarOffer("cal-card-none");
        Fixtures.insertRule(db, none, EligibilityKind.NONE, null, null, null, null, null, null, null);
        Long exact = insertCalendarOffer("cal-card-exact");
        Fixtures.insertRule(db, exact, EligibilityKind.CARD, cardA, null, null, null, null, "Card A only", null);
        Long scoped = insertCalendarOffer("cal-card-scoped");
        Fixtures.insertRule(db, scoped, EligibilityKind.CARD, null, "stc bank|Other Bank", "visa", "credit", null, "Scoped card", null);
        Long other = insertCalendarOffer("cal-card-other");
        Fixtures.insertRule(db, other, EligibilityKind.CARD, cardB, null, null, null, null, "Card B only", null);

        String body = calendarFor(token);
        assertThat(textList(body, "$.offers[*].offerKey")).containsExactlyInAnyOrder(
            "cal-card-unruled",
            "cal-card-none",
            "cal-card-exact",
            "cal-card-scoped"
        );

        String noCardBody = calendarFor(noCardsToken);
        assertThat(textList(noCardBody, "$.offers[*].offerKey")).containsExactlyInAnyOrder(
            "cal-card-unruled",
            "cal-card-none",
            "cal-card-exact",
            "cal-card-scoped",
            "cal-card-other"
        );
    }

    @Test
    void invalid_params_are_400_missing_identity_is_401_and_large_radius_is_clamped() {
        String token = "calendar-validation-token";
        activateAnon(token);
        String base = "lat=" + CENTER_LAT + "&lon=" + CENTER_LON;

        expectProblem(
            webTestClient
                .get()
                .uri("/api/me/calendar?month=2027-13&" + base)
                .cookie("mfg_anon", token)
                .exchange(),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            webTestClient
                .get()
                .uri("/api/me/calendar?month=not-a-month&" + base)
                .cookie("mfg_anon", token)
                .exchange(),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            webTestClient
                .get()
                .uri("/api/me/calendar?month=" + month + "&lon=" + CENTER_LON)
                .cookie("mfg_anon", token)
                .exchange(),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            webTestClient
                .get()
                .uri("/api/me/calendar?month=" + month + "&lat=91&lon=" + CENTER_LON)
                .cookie("mfg_anon", token)
                .exchange(),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            webTestClient
                .get()
                .uri("/api/me/calendar?month=" + month + "&lat=" + CENTER_LAT + "&lon=181")
                .cookie("mfg_anon", token)
                .exchange(),
            HttpStatus.BAD_REQUEST.value()
        );
        expectProblem(
            webTestClient
                .get()
                .uri("/api/me/calendar?month=" + month + "&" + base + "&radius=-1")
                .cookie("mfg_anon", token)
                .exchange(),
            HttpStatus.BAD_REQUEST.value()
        );

        expectProblem(
            webTestClient
                .get()
                .uri("/api/me/calendar?month=" + month + "&" + base)
                .exchange(),
            HttpStatus.UNAUTHORIZED.value()
        );

        insertCalendarOffer("cal-clamp-near");
        Long far = insertOffer("cal-clamp-far", OfferStatus.ACTIVE, DatasetTier.CORE, OfferChannel.IN_STORE, recentVerifiedAt, farBranchId);
        fullMonthWindow(far);

        String clamped = getCalendar(token, "month=" + month + "&" + base + "&radius=999999");
        assertThat(textList(clamped, "$.offers[*].offerKey")).containsExactly("cal-clamp-near");
    }

    @Test
    void non_current_month_timing_uses_full_sale_season_set_and_matches_public_timing() {
        String token = "calendar-season-timing-token";
        activateAnon(token);
        LocalDate today = LocalDate.now(RIYADH);
        YearMonth requested = month.plusMonths(2);
        saveSeason("cal-season-active-now", today.minusDays(2), today.plusDays(2), "https://example.test/seasons/cal-active-now");

        Long offer = insertActiveOffer("cal-future-month-offer");
        Fixtures.insertWindow(
            db,
            offer,
            requested.atDay(1).atStartOfDay(),
            requested.atDay(5).atStartOfDay(),
            null,
            null,
            null,
            "Asia/Riyadh"
        );
        // A current window keeps the offer servable on the public timing endpoint while its calendar month is future.
        Fixtures.insertWindow(
            db,
            offer,
            today.minusDays(2).atStartOfDay(),
            today.plusDays(2).atTime(23, 59, 59),
            null,
            null,
            null,
            "Asia/Riyadh"
        );

        String body = getCalendar(token, "month=" + requested + "&lat=" + CENTER_LAT + "&lon=" + CENTER_LON);

        assertThat(string(body, "$.month")).isEqualTo(requested.toString());
        assertThat(list(body, "$.seasons")).isEmpty();
        assertThat(textList(body, "$.offers[*].offerKey")).containsExactly("cal-future-month-offer");
        int index = offerIndex(body, "cal-future-month-offer");
        assertThat(string(body, "$.offers[" + index + "].timing.answer")).isEqualTo("BUY_NOW");
        assertThat(string(body, "$.offers[" + index + "].timing.reasonCode")).isEqualTo("SALE_SEASON_ACTIVE");
        assertThat(string(body, "$.offers[" + index + "].timing.seasonKey")).isEqualTo("cal-season-active-now");
        assertThat(textList(body, "$.offers[" + index + "].occurrences[*].date")).containsExactly(
            requested.atDay(1).toString(),
            requested.atDay(2).toString(),
            requested.atDay(3).toString(),
            requested.atDay(4).toString(),
            requested.atDay(5).toString()
        );

        String publicTiming = webTestClient
            .get()
            .uri("/api/public/offers/{id}/timing", offer)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
        assertThat(string(publicTiming, "$.answer")).isEqualTo(string(body, "$.offers[" + index + "].timing.answer"));
        assertThat(string(publicTiming, "$.reasonCode")).isEqualTo(string(body, "$.offers[" + index + "].timing.reasonCode"));
        assertThat(string(publicTiming, "$.seasonKey")).isEqualTo(string(body, "$.offers[" + index + "].timing.seasonKey"));
    }

    private Long insertOffer(
        String key,
        OfferStatus status,
        DatasetTier tier,
        OfferChannel channel,
        LocalDateTime verifiedAt,
        Long branch
    ) {
        return Fixtures.insertOffer(
            db,
            key,
            tier,
            status,
            "Calendar " + key,
            null,
            "Summary " + key,
            null,
            OfferCategory.DINING,
            channel,
            OfferCondition.NEW,
            new BigDecimal("10.00"),
            new BigDecimal("20.00"),
            "SAR",
            "https://example.test/offers/" + key,
            verifiedAt,
            "HIGH",
            null,
            null,
            null,
            merchantId,
            branch
        );
    }

    private Long insertActiveOffer(String key) {
        return insertOffer(key, OfferStatus.ACTIVE, DatasetTier.CORE, OfferChannel.IN_STORE, recentVerifiedAt, nearBranchId);
    }

    private void fullMonthWindow(Long offerId) {
        Fixtures.insertWindow(
            db,
            offerId,
            monthStart.atStartOfDay(),
            month.plusMonths(1).atDay(1).atStartOfDay(),
            null,
            null,
            null,
            "Asia/Riyadh"
        );
    }

    private Long insertCalendarOffer(String key) {
        Long id = insertActiveOffer(key);
        fullMonthWindow(id);
        return id;
    }

    private void saveSeason(String key, LocalDate startDate, LocalDate endDate, String sourceUrl) {
        saleSeasons
            .save(
                new SaleSeason()
                    .key(key)
                    .nameEn(key + " EN")
                    .nameAr(key + " AR")
                    .startDate(startDate)
                    .endDate(endDate)
                    .region("KSA")
                    .confidence(OfferConfidence.HIGH)
                    .sourceUrl(sourceUrl)
                    .lastVerifiedAt(Instant.parse("2026-12-25T00:00:00Z"))
                    .notes("calendar probe season")
            )
            .block();
    }

    private void insertOccasion(String token, String title, LocalDate date) {
        db.sql(
            "INSERT INTO commitment (user_key, kind, status, title, starts_at, deadline, city, budget_amount) " +
                "VALUES (:userKey, 'OCCASION', 'ACTIVE', :title, :startsAt, :deadline, 'Riyadh', 100)"
        )
            .bind("userKey", "anon:" + token)
            .bind("title", title)
            .bind("startsAt", LocalDateTime.of(date.getYear(), date.getMonth(), 1, 10, 0))
            .bind("deadline", LocalDateTime.of(date, LocalTime.of(23, 59, 59)))
            .fetch()
            .rowsUpdated()
            .block();
    }

    private void activateAnon(String token) {
        identityRepository.insert(IdentityKeys.hashToken(token), Instant.now()).block();
    }

    private String calendarFor(String token) {
        return getCalendar(token, "month=" + month + "&lat=" + CENTER_LAT + "&lon=" + CENTER_LON);
    }

    private String getCalendar(String token, String query) {
        WebTestClient.RequestHeadersSpec<?> spec = webTestClient.get().uri("/api/me/calendar?" + query);
        if (token != null) {
            spec = spec.cookie("mfg_anon", token);
        }
        return spec
            .exchange()
            .expectStatus()
            .isOk()
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    }

    private void expectProblem(WebTestClient.ResponseSpec response, int status) {
        response.expectStatus().isEqualTo(status);
        response.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        String body = response.expectBody(String.class).returnResult().getResponseBody();
        assertThat(body).as("problem detail body").isNotNull();
        assertThat(((Number) JsonPath.read(body, "$.status")).intValue()).isEqualTo(status);
    }

    private int offerIndex(String body, String offerKey) {
        List<String> keys = textList(body, "$.offers[*].offerKey");
        int index = keys.indexOf(offerKey);
        assertThat(index).as("offer %s must be present in %s", offerKey, keys).isGreaterThanOrEqualTo(0);
        return index;
    }

    private static Object read(String body, String path) {
        return JsonPath.using(JSON).parse(body).read(path);
    }

    private static String string(String body, String path) {
        Object value = read(body, path);
        return value == null ? null : String.valueOf(value);
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(String body, String path) {
        Object value = read(body, path);
        return value == null ? List.of() : (List<Object>) value;
    }

    private static List<String> textList(String body, String path) {
        return list(body, path).stream().map(String::valueOf).toList();
    }
}
