import 'app/config/dayjs';

import React, { useCallback, useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Translate, translate } from 'react-jhipster';
import dayjs from 'dayjs';

import { useAppDispatch } from 'app/config/store';

import { CITY_REGISTRY, type CityKey } from '../../browse/cities';
import { LocationPicker } from '../../browse/components/LocationPicker';
import type { OccasionView } from '../api/types';
import { CALENDAR_MAX_RADIUS_KM, CALENDAR_MIN_RADIUS_KM, currentMonthKey } from '../calendar-utils';
import { loadCalendar, removeOccasion, selectCalendar, setCity, setMonth, setRadiusKm, type CalendarState } from '../store/calendar-slice';
import { CalendarMonthGrid } from './CalendarMonthGrid';
import { OccasionForm } from './OccasionForm';
import { localizedSeasonName } from './TimingBadge';

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

export const CalendarPage = () => {
  const dispatch = useAppDispatch();
  const calendar = useSelector<{ calendar: CalendarState }, CalendarState>(selectCalendar);
  const locale = useSelector<{ locale?: { currentLocale?: string } }, string>(state => state.locale?.currentLocale || 'en');
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<OccasionView | null>(null);

  useEffect(() => {
    dispatch(loadCalendar());
  }, [dispatch, calendar.month, calendar.city, calendar.radiusKm]);

  const monthTitle = dayjs(`${calendar.month}-01`).locale(locale).format('MMMM YYYY');

  const handlePreviousMonth = () => {
    dispatch(setMonth(dayjs(`${calendar.month}-01`).subtract(1, 'month').format('YYYY-MM')));
  };

  const handleNextMonth = () => {
    dispatch(setMonth(dayjs(`${calendar.month}-01`).add(1, 'month').format('YYYY-MM')));
  };

  const handleToday = () => {
    dispatch(setMonth(currentMonthKey()));
  };

  const handleSelectCity = (city: CityKey) => {
    dispatch(setCity(city));
  };

  const handleUseMyLocation = useCallback(() => {
    if (typeof navigator === 'undefined' || !navigator.geolocation || typeof navigator.geolocation.getCurrentPosition !== 'function') {
      return;
    }
    navigator.geolocation.getCurrentPosition(
      position => {
        const { latitude, longitude } = position.coords;
        const nearest = CITY_REGISTRY.reduce(
          (best, entry) => {
            const dLat = entry.latitude - latitude;
            const dLon = entry.longitude - longitude;
            const distance = dLat * dLat + dLon * dLon;
            return distance < best.distance ? { key: entry.key, distance } : best;
          },
          { key: CITY_REGISTRY[0].key, distance: Number.POSITIVE_INFINITY },
        );
        dispatch(setCity(nearest.key));
      },
      () => undefined,
    );
  }, [dispatch]);

  const handleRadiusChange = (event: React.ChangeEvent<HTMLInputElement>) => {
    dispatch(setRadiusKm(Number(event.target.value)));
  };

  const closeForm = () => {
    setFormOpen(false);
    setEditing(null);
  };

  const openAddForm = () => {
    setEditing(null);
    setFormOpen(true);
  };

  const openEditForm = (occasion: OccasionView) => {
    setEditing(occasion);
    setFormOpen(true);
  };

  const handleDeleteOccasion = async (occasion: OccasionView) => {
    const prompt = translate('mfgCalendar.occasions.confirmDelete', { title: occasion.title }) as string;
    const confirmed = typeof window !== 'undefined' && typeof window.confirm === 'function' ? window.confirm(prompt) : true;
    if (!confirmed) {
      return;
    }
    if (editing?.id === occasion.id) {
      closeForm();
    }
    await dispatch(removeOccasion(occasion.id));
  };

  const data = calendar.data;
  const hasOfferOccurrences = data ? data.offers.some(offer => offer.occurrences.length > 0) : false;

  return (
    <div className="calendar-page" data-testid="calendar-page">
      <header className="calendar-page__header">
        <h1 className="calendar-page__title" data-cy="calendar-title">
          <Translate contentKey="mfgCalendar.title" />
        </h1>
        <nav className="calendar-nav" aria-label={translate('mfgCalendar.title') as string}>
          <button
            type="button"
            className="btn btn-sm btn-outline-secondary calendar-nav__button"
            data-cy="calendar-prev"
            aria-label={translate('mfgCalendar.previousMonth') as string}
            onClick={handlePreviousMonth}
          >
            {translate('mfgCalendar.previousMonth')}
          </button>
          <h2 className="calendar-nav__month" data-cy="calendar-month-title">
            {monthTitle}
          </h2>
          <button
            type="button"
            className="btn btn-sm btn-outline-secondary calendar-nav__button"
            data-cy="calendar-next"
            aria-label={translate('mfgCalendar.nextMonth') as string}
            onClick={handleNextMonth}
          >
            {translate('mfgCalendar.nextMonth')}
          </button>
          <button
            type="button"
            className="btn btn-sm btn-primary calendar-nav__button"
            data-cy="calendar-today"
            aria-label={translate('mfgCalendar.today') as string}
            onClick={handleToday}
          >
            {translate('mfgCalendar.today')}
          </button>
        </nav>
      </header>

      <section className="calendar-filters" data-cy="calendar-filters">
        <div className="calendar-filters__group">
          <span className="calendar-filters__label">{translate('mfgCalendar.filters.cityLabel')}</span>
          <LocationPicker city={calendar.city} onSelectCity={handleSelectCity} onUseMyLocation={handleUseMyLocation} />
        </div>
        <div className="calendar-filters__group calendar-filters__radius">
          <label className="calendar-filters__label" htmlFor="mfg-calendar-radius">
            {translate('mfgCalendar.filters.radiusLabel')}
          </label>
          <input
            id="mfg-calendar-radius"
            type="range"
            className="form-range"
            min={CALENDAR_MIN_RADIUS_KM}
            max={CALENDAR_MAX_RADIUS_KM}
            step={1}
            value={calendar.radiusKm}
            data-cy="calendar-radius"
            aria-label={translate('mfgCalendar.filters.radiusLabel') as string}
            aria-valuetext={translate('mfgCalendar.filters.radiusKm', { km: calendar.radiusKm }) as string}
            onChange={handleRadiusChange}
          />
          <output className="calendar-filters__radius-value" data-cy="calendar-radius-value">
            {translate('mfgCalendar.filters.radiusKm', { km: calendar.radiusKm })}
          </output>
        </div>
      </section>

      {calendar.occasionError ? (
        <div className="alert alert-danger calendar-page__occasion-error" role="alert" data-cy="occasion-error">
          <Translate contentKey="mfgCalendar.occasions.saveFailed" /> <span>{calendar.occasionError}</span>
        </div>
      ) : null}

      {calendar.loading ? (
        <p className="calendar-state" role="status" data-cy="calendar-loading">
          {translate('mfgCalendar.loading')}
        </p>
      ) : null}

      {calendar.error ? (
        <div className="alert alert-danger calendar-state calendar-state--error" role="alert" data-cy="calendar-error">
          <span>{translate('mfgCalendar.error')}</span>{' '}
          <button type="button" className="btn btn-sm btn-outline-danger" data-cy="calendar-retry" onClick={() => dispatch(loadCalendar())}>
            {translate('mfgCalendar.retry')}
          </button>
        </div>
      ) : null}

      {data ? (
        <>
          <section className="calendar-panel calendar-seasons" data-cy="calendar-seasons">
            <h2 className="calendar-panel__heading" data-cy="seasons-heading">
              <Translate contentKey="mfgCalendar.seasons.title" />
            </h2>
            {data.seasons.length === 0 ? (
              <p className="calendar-panel__empty" data-cy="seasons-empty">
                {translate('mfgCalendar.seasons.empty')}
              </p>
            ) : (
              <ul className="calendar-seasons__list">
                {data.seasons.map(season => (
                  <li key={season.id} className="calendar-seasons__item" data-cy={`season-${season.key}`}>
                    <span className="calendar-season__name" data-cy={`season-name-${season.key}`}>
                      {localizedSeasonName(season.nameEn, season.nameAr, locale, season.key)}
                    </span>{' '}
                    <span className="calendar-season__dates">
                      {clean(season.startDate).slice(0, 10)} – {clean(season.endDate).slice(0, 10)}
                    </span>{' '}
                    {season.sourceUrl ? (
                      <a
                        className="calendar-season__source"
                        href={season.sourceUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        data-cy={`season-source-${season.key}`}
                      >
                        {translate('mfgCalendar.seasons.source')}
                      </a>
                    ) : (
                      <span className="calendar-season__unsourced" data-cy={`season-unsourced-${season.key}`}>
                        {translate('mfgCalendar.seasons.unsourced')}
                      </span>
                    )}
                    {season.lastVerifiedAt ? (
                      <>
                        {' '}
                        <span className="calendar-season__verified" data-cy={`season-verified-${season.key}`}>
                          {translate('mfgCalendar.seasons.verified', { date: clean(season.lastVerifiedAt).slice(0, 10) })}
                        </span>
                      </>
                    ) : null}
                  </li>
                ))}
              </ul>
            )}
          </section>

          <div className="calendar-panel calendar-occasions-head">
            <h2 className="calendar-panel__heading" data-cy="occasions-heading">
              <Translate contentKey="mfgCalendar.occasions.title" />
            </h2>
            <button type="button" className="btn btn-primary" data-cy="occasion-add" onClick={openAddForm}>
              {translate('mfgCalendar.occasions.add')}
            </button>
            {data.occasions.length === 0 ? (
              <p className="calendar-panel__empty" data-cy="occasions-empty">
                {translate('mfgCalendar.occasions.empty')}
              </p>
            ) : null}
          </div>

          {formOpen ? (
            <OccasionForm
              key={editing ? editing.id : 'new'}
              occasion={editing}
              defaultDate={`${calendar.month}-01`}
              onSaved={closeForm}
              onCancel={closeForm}
            />
          ) : null}

          <section className="calendar-panel calendar-offers" data-cy="calendar-offers">
            <h2 className="calendar-panel__heading" data-cy="offers-heading">
              <Translate contentKey="mfgCalendar.offers.title" />
            </h2>
            {!hasOfferOccurrences ? (
              <p className="calendar-panel__empty" data-cy="offers-empty">
                {translate('mfgCalendar.offers.empty')}
              </p>
            ) : null}
          </section>

          <CalendarMonthGrid
            month={calendar.month}
            data={data}
            locale={locale}
            onEditOccasion={openEditForm}
            onDeleteOccasion={handleDeleteOccasion}
          />
        </>
      ) : null}
    </div>
  );
};

export default CalendarPage;
