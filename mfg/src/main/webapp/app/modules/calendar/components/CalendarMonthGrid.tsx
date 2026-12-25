import React from 'react';
import { translate } from 'react-jhipster';

import { displayLocalized } from '../../browse/display-text';
import type { CalendarMonthView, OccasionView } from '../api/types';
import { buildMonthGrid, type CalendarDay } from '../calendar-utils';
import { localizedSeasonName, TimingBadge } from './TimingBadge';

const WEEKDAYS = ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'] as const;

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

const formatTime = (value?: string | null): string => clean(value).slice(0, 5);

const dateOnly = (value?: string | null): string => clean(value).slice(0, 10);

const seasonActiveOn = (season: CalendarMonthView['seasons'][number], date: string): boolean => {
  const start = dateOnly(season.startDate);
  const end = dateOnly(season.endDate);
  return Boolean(start && end && date >= start && date <= end);
};

export interface CalendarMonthGridProps {
  month: string;
  data: CalendarMonthView;
  locale: string;
  onEditOccasion: (occasion: OccasionView) => void;
  onDeleteOccasion: (occasion: OccasionView) => void;
}

interface DayCellProps {
  day: CalendarDay;
  data: CalendarMonthView;
  locale: string;
  onEditOccasion: (occasion: OccasionView) => void;
  onDeleteOccasion: (occasion: OccasionView) => void;
}

const DayCell = ({ day, data, locale, onEditOccasion, onDeleteOccasion }: DayCellProps) => {
  const seasons = day.inMonth ? data.seasons.filter(season => seasonActiveOn(season, day.date)) : [];
  const offerOccurrences = day.inMonth
    ? data.offers.flatMap(offer =>
        offer.occurrences
          .filter(occurrence => dateOnly(occurrence.date) === day.date)
          .map((occurrence, index) => ({ offer, occurrence, index })),
      )
    : [];
  const occasions = day.inMonth ? data.occasions.filter(occasion => dateOnly(occasion.date) === day.date) : [];

  const classes = ['calendar-day', day.inMonth ? 'calendar-day--in-month' : 'calendar-day--outside'].join(' ');

  return (
    <div
      className={classes}
      role="gridcell"
      data-cy={`calendar-day-${day.date}`}
      data-in-month={day.inMonth ? 'true' : 'false'}
      aria-label={translate('mfgCalendar.dayAriaLabel', { date: day.date }) as string}
    >
      <div className="calendar-day__head">
        <span className="calendar-day__number">{day.dayOfMonth}</span>
      </div>

      {seasons.length > 0 ? (
        <div className="calendar-day__seasons">
          {seasons.map(season => (
            <span key={season.id} className="calendar-pill calendar-pill--season" data-cy={`day-season-${day.date}-${season.key}`}>
              {localizedSeasonName(season.nameEn, season.nameAr, locale, season.key)}
            </span>
          ))}
        </div>
      ) : null}

      {offerOccurrences.length > 0 ? (
        <div className="calendar-day__offers">
          {offerOccurrences.map(({ offer, occurrence, index }) => {
            const title = displayLocalized(offer.titleEn, offer.titleAr, locale).text || clean(offer.offerKey) || `#${offer.id}`;
            const start = formatTime(occurrence.startTime);
            const end = formatTime(occurrence.endTime);
            const recurring = offer.occurrences.length > 1;
            return (
              <div
                key={`${offer.id}-${occurrence.date}-${index}`}
                className="calendar-entry calendar-entry--offer"
                data-cy={`day-offer-${day.date}-${offer.id}`}
              >
                <span className="calendar-entry__title" data-cy={`offer-title-${day.date}-${offer.id}`}>
                  {title}
                </span>
                {recurring ? (
                  <span className="calendar-pill calendar-pill--recurring" data-cy={`offer-recurring-${day.date}-${offer.id}`}>
                    {translate('mfgCalendar.offers.recurring')}
                  </span>
                ) : null}
                {start || end ? (
                  <span className="calendar-entry__time">
                    {start}
                    {start && end ? '–' : ''}
                    {end}
                  </span>
                ) : null}
                <TimingBadge timing={offer.timing} className="calendar-entry__timing" />
              </div>
            );
          })}
        </div>
      ) : null}

      {occasions.length > 0 ? (
        <div className="calendar-day__occasions">
          {occasions.map(occasion => (
            <div key={occasion.id} className="calendar-entry calendar-entry--occasion" data-cy={`day-occasion-${occasion.id}`}>
              <span className="calendar-entry__title" data-cy={`occasion-title-${occasion.id}`}>
                {occasion.title}
              </span>
              <span className="calendar-entry__meta">
                {clean(occasion.city) ? (
                  <span className="calendar-entry__city" data-cy={`occasion-city-${occasion.id}`}>
                    {occasion.city}
                  </span>
                ) : null}
                {occasion.budgetAmount !== null && occasion.budgetAmount !== undefined ? (
                  <span className="calendar-entry__budget" data-cy={`occasion-budget-${occasion.id}`}>
                    <span>{translate('mfgCalendar.occasions.budget')}</span> <span>{occasion.budgetAmount}</span>
                  </span>
                ) : null}
              </span>
              <span className="calendar-entry__actions">
                <button
                  type="button"
                  className="btn btn-sm btn-outline-secondary"
                  data-cy={`occasion-edit-${occasion.id}`}
                  aria-label={translate('mfgCalendar.occasions.edit') as string}
                  onClick={() => onEditOccasion(occasion)}
                >
                  {translate('mfgCalendar.occasions.edit')}
                </button>
                <button
                  type="button"
                  className="btn btn-sm btn-outline-danger"
                  data-cy={`occasion-delete-${occasion.id}`}
                  aria-label={translate('mfgCalendar.occasions.delete') as string}
                  onClick={() => onDeleteOccasion(occasion)}
                >
                  {translate('mfgCalendar.occasions.delete')}
                </button>
              </span>
            </div>
          ))}
        </div>
      ) : null}
    </div>
  );
};

export const CalendarMonthGrid = ({ month, data, locale, onEditOccasion, onDeleteOccasion }: CalendarMonthGridProps) => {
  const weeks = buildMonthGrid(month);

  return (
    <div className="calendar-grid" role="grid" aria-label={translate('mfgCalendar.title') as string} data-cy="calendar-grid">
      <div className="calendar-grid__weekdays" role="row">
        {WEEKDAYS.map(key => (
          <div key={key} className="calendar-grid__weekday" role="columnheader">
            {translate(`mfgCalendar.weekdays.${key}`)}
          </div>
        ))}
      </div>
      {weeks.map(week => (
        <div key={week[0].date} className="calendar-grid__week" role="row">
          {week.map(day => (
            <DayCell
              key={day.date}
              day={day}
              data={data}
              locale={locale}
              onEditOccasion={onEditOccasion}
              onDeleteOccasion={onDeleteOccasion}
            />
          ))}
        </div>
      ))}
    </div>
  );
};

export default CalendarMonthGrid;
