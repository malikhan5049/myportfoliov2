package com.okta.developer.mfg.service.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.repository.CalendarWindowRow;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class CalendarOccurrencesTest {

    /** 2027-02-01 is a Monday. */
    private static final YearMonth FEB_2027 = YearMonth.of(2027, 2);

    @Test
    void weekday_window_daysOfWeek_MON_TUE_on_2027_02_month_emits_only_matching_days_sorted() {
        CalendarWindowRow window = new CalendarWindowRow(
            1L,
            10L,
            LocalDate.of(2027, 1, 15),
            LocalDate.of(2027, 3, 10),
            "MON,TUE",
            LocalTime.of(10, 0),
            LocalTime.of(12, 0),
            "Asia/Riyadh"
        );

        List<CalendarOccurrenceView> occurrences = CalendarOccurrences.occurrencesFor(window, FEB_2027);

        assertThat(occurrences)
            .containsExactly(
                at(2027, 2, 1, 10, 0, 12, 0),
                at(2027, 2, 2, 10, 0, 12, 0),
                at(2027, 2, 8, 10, 0, 12, 0),
                at(2027, 2, 9, 10, 0, 12, 0),
                at(2027, 2, 15, 10, 0, 12, 0),
                at(2027, 2, 16, 10, 0, 12, 0),
                at(2027, 2, 22, 10, 0, 12, 0),
                at(2027, 2, 23, 10, 0, 12, 0)
            )
            .allSatisfy(occurrence -> assertThat(occurrence.date().getDayOfWeek()).isIn(DayOfWeek.MONDAY, DayOfWeek.TUESDAY));
    }

    @Test
    void blank_daysOfWeek_emits_every_date_in_month_clamped_by_validFrom_validTo() {
        CalendarWindowRow clamped = new CalendarWindowRow(
            1L,
            11L,
            LocalDate.of(2027, 2, 10),
            LocalDate.of(2027, 2, 12),
            "   ",
            null,
            null,
            null
        );
        CalendarWindowRow unbounded = new CalendarWindowRow(1L, 12L, null, null, null, null, null, null);

        List<CalendarOccurrenceView> clampedOccurrences = CalendarOccurrences.occurrencesFor(clamped, FEB_2027);
        assertThat(clampedOccurrences)
            .extracting(CalendarOccurrenceView::date)
            .containsExactly(LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 11), LocalDate.of(2027, 2, 12));
        assertThat(clampedOccurrences).allSatisfy(occurrence -> {
            assertThat(occurrence.startTime()).isNull();
            assertThat(occurrence.endTime()).isNull();
        });

        List<CalendarOccurrenceView> unboundedOccurrences = CalendarOccurrences.occurrencesFor(unbounded, FEB_2027);
        assertThat(unboundedOccurrences).hasSize(28);
        assertThat(unboundedOccurrences.getFirst().date()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(unboundedOccurrences.getLast().date()).isEqualTo(LocalDate.of(2027, 2, 28));
    }

    @Test
    void blank_startTime_emits_null_startTime_and_null_endTime_emits_null_endTime_and_explicit_times_preserved() {
        CalendarWindowRow allBlank = new CalendarWindowRow(
            1L,
            20L,
            LocalDate.of(2027, 2, 5),
            LocalDate.of(2027, 2, 5),
            "FRI",
            null,
            null,
            "Asia/Riyadh"
        );
        CalendarWindowRow endOnly = new CalendarWindowRow(
            1L,
            21L,
            LocalDate.of(2027, 2, 5),
            LocalDate.of(2027, 2, 5),
            "FRI",
            null,
            LocalTime.of(18, 0),
            "Asia/Riyadh"
        );
        CalendarWindowRow explicitTimes = new CalendarWindowRow(
            1L,
            22L,
            LocalDate.of(2027, 2, 5),
            LocalDate.of(2027, 2, 5),
            "FRI",
            LocalTime.of(9, 30),
            LocalTime.of(17, 45),
            "Asia/Riyadh"
        );

        assertThat(CalendarOccurrences.occurrencesFor(allBlank, FEB_2027)).containsExactly(
            new CalendarOccurrenceView(LocalDate.of(2027, 2, 5), null, null)
        );
        assertThat(CalendarOccurrences.occurrencesFor(endOnly, FEB_2027)).containsExactly(
            new CalendarOccurrenceView(LocalDate.of(2027, 2, 5), null, LocalTime.of(18, 0))
        );
        assertThat(CalendarOccurrences.occurrencesFor(explicitTimes, FEB_2027)).containsExactly(
            new CalendarOccurrenceView(LocalDate.of(2027, 2, 5), LocalTime.of(9, 30), LocalTime.of(17, 45))
        );
    }

    @Test
    void window_starting_before_month_emits_only_month_dates_and_ending_after_month_does_not_leak_into_next_month() {
        CalendarWindowRow startsBefore = new CalendarWindowRow(
            1L,
            30L,
            LocalDate.of(2027, 1, 20),
            LocalDate.of(2027, 2, 10),
            null,
            LocalTime.of(8, 0),
            LocalTime.of(9, 0),
            "Asia/Riyadh"
        );
        CalendarWindowRow endsAfter = new CalendarWindowRow(
            1L,
            31L,
            LocalDate.of(2027, 2, 20),
            LocalDate.of(2027, 4, 2),
            null,
            LocalTime.of(8, 0),
            LocalTime.of(9, 0),
            "Asia/Riyadh"
        );

        List<CalendarOccurrenceView> leading = CalendarOccurrences.occurrencesFor(startsBefore, FEB_2027);
        assertThat(leading).hasSize(10);
        assertThat(leading.getFirst().date()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(leading.getLast().date()).isEqualTo(LocalDate.of(2027, 2, 10));
        assertThat(leading).allSatisfy(occurrence -> assertThat(YearMonth.from(occurrence.date())).isEqualTo(FEB_2027));

        List<CalendarOccurrenceView> trailing = CalendarOccurrences.occurrencesFor(endsAfter, FEB_2027);
        assertThat(trailing).hasSize(9);
        assertThat(trailing.getFirst().date()).isEqualTo(LocalDate.of(2027, 2, 20));
        assertThat(trailing.getLast().date()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(trailing).allSatisfy(occurrence -> assertThat(YearMonth.from(occurrence.date())).isEqualTo(FEB_2027));
    }

    @Test
    void month_with_31_days_ends_on_2027_01_31_no_adjacent_month_dates() {
        YearMonth january = YearMonth.of(2027, 1);
        CalendarWindowRow unbounded = new CalendarWindowRow(1L, 40L, null, null, null, null, null, null);
        CalendarWindowRow straddling = new CalendarWindowRow(
            1L,
            41L,
            LocalDate.of(2026, 12, 15),
            LocalDate.of(2027, 2, 2),
            "",
            null,
            null,
            "Asia/Riyadh"
        );

        List<CalendarOccurrenceView> unboundedOccurrences = CalendarOccurrences.occurrencesFor(unbounded, january);
        assertThat(unboundedOccurrences).hasSize(31);
        assertThat(unboundedOccurrences.getFirst().date()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(unboundedOccurrences.getLast().date()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(unboundedOccurrences).allSatisfy(occurrence -> assertThat(YearMonth.from(occurrence.date())).isEqualTo(january));

        List<CalendarOccurrenceView> straddlingOccurrences = CalendarOccurrences.occurrencesFor(straddling, january);
        assertThat(straddlingOccurrences).hasSize(31);
        assertThat(straddlingOccurrences.getFirst().date()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(straddlingOccurrences.getLast().date()).isEqualTo(LocalDate.of(2027, 1, 31));
    }

    private static CalendarOccurrenceView at(int year, int month, int day, int startHour, int startMinute, int endHour, int endMinute) {
        return new CalendarOccurrenceView(
            LocalDate.of(year, month, day),
            LocalTime.of(startHour, startMinute),
            LocalTime.of(endHour, endMinute)
        );
    }
}
