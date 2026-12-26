package com.okta.developer.mfg.service.calendar;

import com.okta.developer.mfg.config.OfferLifecycleProperties;
import com.okta.developer.mfg.domain.SaleSeason;
import com.okta.developer.mfg.repository.CalendarOfferRow;
import com.okta.developer.mfg.repository.CalendarQuery;
import com.okta.developer.mfg.repository.CalendarRepository;
import com.okta.developer.mfg.repository.CalendarWindowRow;
import com.okta.developer.mfg.repository.OfferWindowView;
import com.okta.developer.mfg.repository.SaleSeasonRepository;
import com.okta.developer.mfg.service.browse.SaleSeasonView;
import com.okta.developer.mfg.service.ledger.OccasionService;
import com.okta.developer.mfg.service.ledger.OccasionView;
import com.okta.developer.mfg.service.me.MeProfileService;
import com.okta.developer.mfg.service.timing.TimingAnswerView;
import com.okta.developer.mfg.service.timing.TimingRules;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Assembles one calendar month for the resolved identity: the sourced sale seasons overlapping the month, the
 * servable offers within the caller's radius whose windows fall in the month (expanded into occurrences and
 * de-duplicated per offer), each offer's timing answer, and the caller's planned occasions for the month.
 */
@Service
public class CalendarService {

    private static final Comparator<SaleSeason> SEASON_ORDER = Comparator.comparing(SaleSeason::getStartDate).thenComparing(
        SaleSeason::getKey,
        Comparator.nullsLast(String::compareTo)
    );

    private final CalendarRepository calendar;
    private final SaleSeasonRepository saleSeasons;
    private final MeProfileService meProfile;
    private final OccasionService occasionService;
    private final TimingRules timingRules;
    private final OfferLifecycleProperties properties;
    private final Clock clock;

    public CalendarService(
        CalendarRepository calendar,
        SaleSeasonRepository saleSeasons,
        MeProfileService meProfile,
        OccasionService occasionService,
        TimingRules timingRules,
        OfferLifecycleProperties properties,
        Clock clock
    ) {
        this.calendar = calendar;
        this.saleSeasons = saleSeasons;
        this.meProfile = meProfile;
        this.occasionService = occasionService;
        this.timingRules = timingRules;
        this.properties = properties;
        this.clock = clock;
    }

    public Mono<CalendarMonthView> monthView(String userKey, YearMonth month, double latitude, double longitude, int radiusMetres) {
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.atEndOfMonth();
        LocalDate nextMonthStart = month.plusMonths(1).atDay(1);

        // Timing evaluates every sourced season regardless of month overlap (D4-6); only the response's season list
        // is filtered to the requested month.
        Mono<List<SaleSeason>> seasonsMono = saleSeasons.findAll().sort(SEASON_ORDER).collectList();
        Mono<List<Long>> cardIdsMono = meProfile
            .listCards(userKey)
            .map(MeProfileService.UserCardView::cardProductId)
            .filter(Objects::nonNull)
            .distinct()
            .collectList();
        Mono<List<OccasionView>> occasionsMono = occasionService.list(userKey, monthStart, monthEnd).collectList();

        return Mono.zip(seasonsMono, cardIdsMono, occasionsMono).flatMap(tuple -> {
            List<SaleSeason> allSeasons = tuple.getT1();
            List<SaleSeasonView> seasonViews = allSeasons
                .stream()
                .filter(season -> overlaps(season, monthStart, monthEnd))
                .map(CalendarService::toSeasonView)
                .toList();
            CalendarQuery query = new CalendarQuery(monthStart, nextMonthStart, latitude, longitude, radiusMetres, tuple.getT2());
            return calendar
                .findOffers(query, properties.freshnessTtlDays())
                .collectList()
                .flatMap(rows ->
                    withWindows(rows, month, allSeasons).map(offers ->
                        new CalendarMonthView(month.toString(), seasonViews, offers, tuple.getT3())
                    )
                );
        });
    }

    private Mono<List<CalendarOfferView>> withWindows(List<CalendarOfferRow> rows, YearMonth month, List<SaleSeason> seasons) {
        if (rows.isEmpty()) {
            return Mono.just(List.of());
        }
        List<Long> ids = rows.stream().map(CalendarOfferRow::id).toList();
        return calendar
            .findWindows(ids)
            .collectList()
            .map(windows -> buildOffers(rows, windows, month, seasons));
    }

    private List<CalendarOfferView> buildOffers(
        List<CalendarOfferRow> rows,
        List<CalendarWindowRow> windows,
        YearMonth month,
        List<SaleSeason> seasons
    ) {
        Map<Long, List<CalendarWindowRow>> windowsByOffer = new LinkedHashMap<>();
        for (CalendarWindowRow window : windows) {
            windowsByOffer.computeIfAbsent(window.offerId(), key -> new ArrayList<>()).add(window);
        }
        List<CalendarOfferView> offers = new ArrayList<>();
        for (CalendarOfferRow row : rows) {
            List<CalendarWindowRow> offerWindows = windowsByOffer.getOrDefault(row.id(), List.of());
            TreeSet<CalendarOccurrenceView> occurrences = new TreeSet<>(CalendarOccurrences.order());
            for (CalendarWindowRow window : offerWindows) {
                occurrences.addAll(CalendarOccurrences.occurrencesFor(window, month));
            }
            if (occurrences.isEmpty()) {
                continue;
            }
            List<OfferWindowView> windowViews = offerWindows.stream().map(CalendarService::toWindowView).toList();
            TimingAnswerView timing = timingRules.answer(row.id(), row.branchCity(), windowViews, seasons, clock.instant());
            offers.add(
                new CalendarOfferView(
                    row.id(),
                    row.offerKey(),
                    row.titleEn(),
                    row.titleAr(),
                    row.summaryEn(),
                    row.summaryAr(),
                    row.category(),
                    row.channel(),
                    row.price(),
                    row.originalPrice(),
                    row.currency(),
                    row.merchantNameEn(),
                    row.merchantNameAr(),
                    row.branchCity(),
                    row.eligibilityTextEn(),
                    row.eligibilityTextAr(),
                    row.sourceUrl(),
                    row.lastVerifiedAt(),
                    row.confidence(),
                    row.branchId(),
                    row.distanceMetres(),
                    List.copyOf(occurrences),
                    timing
                )
            );
        }
        return offers;
    }

    private static boolean overlaps(SaleSeason season, LocalDate monthStart, LocalDate monthEnd) {
        if (season.getStartDate() == null || season.getEndDate() == null) {
            return false;
        }
        return !season.getStartDate().isAfter(monthEnd) && !season.getEndDate().isBefore(monthStart);
    }

    private static OfferWindowView toWindowView(CalendarWindowRow window) {
        return new OfferWindowView(
            window.id(),
            window.validFrom(),
            window.validTo(),
            window.daysOfWeek(),
            window.startTime(),
            window.endTime(),
            window.timezone()
        );
    }

    private static SaleSeasonView toSeasonView(SaleSeason season) {
        return new SaleSeasonView(
            season.getId(),
            season.getKey(),
            season.getNameEn(),
            season.getNameAr(),
            season.getStartDate(),
            season.getEndDate(),
            season.getRegion(),
            season.getConfidence(),
            season.getSourceUrl(),
            season.getLastVerifiedAt()
        );
    }
}
