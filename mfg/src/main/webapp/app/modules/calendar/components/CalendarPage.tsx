import 'app/config/dayjs';

import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useSelector } from 'react-redux';
import { Translate, translate } from 'react-jhipster';
import dayjs from 'dayjs';

import { useAppDispatch } from 'app/config/store';

import type { OccasionView } from '../api/types';
import { CALENDAR_MAX_RADIUS_KM, CALENDAR_MIN_RADIUS_KM, currentMonthKey } from '../calendar-utils';
import {
  loadCalendar,
  removeOccasion,
  selectCalendar,
  setCoords,
  setMonth,
  setRadiusKm,
  type CalendarState,
} from '../store/calendar-slice';
import { CalendarMonthGrid } from './CalendarMonthGrid';
import { OccasionForm } from './OccasionForm';
import { localizedSeasonName } from './TimingBadge';

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

const GEOLOCATION_OPTIONS: PositionOptions = {
  timeout: 10000,
  maximumAge: 300000,
};

type LocationStatus = 'locating' | 'ready' | 'denied';

export const CalendarPage = () => {
  const dispatch = useAppDispatch();
  const calendar = useSelector<{ calendar: CalendarState }, CalendarState>(selectCalendar);
  const locale = useSelector<{ locale?: { currentLocale?: string } }, string>(state => state.locale?.currentLocale || 'en');
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<OccasionView | null>(null);
  const [locationStatus, setLocationStatus] = useState<LocationStatus>('locating');

  const mountedRef = useRef(false);
  const geolocationGenerationRef = useRef(0);

  const requestLocation = useCallback(() => {
    const generation = geolocationGenerationRef.current + 1;
    geolocationGenerationRef.current = generation;
    setLocationStatus('locating');
    if (typeof navigator === 'undefined' || !navigator.geolocation || typeof navigator.geolocation.getCurrentPosition !== 'function') {
      dispatch(setCoords(null));
      setLocationStatus('denied');
      return;
    }
    try {
      navigator.geolocation.getCurrentPosition(
        position => {
          if (!mountedRef.current || geolocationGenerationRef.current !== generation) {
            return;
          }
          const { latitude, longitude } = position.coords;
          dispatch(setCoords({ lat: latitude, lon: longitude }));
          setLocationStatus('ready');
        },
        () => {
          if (!mountedRef.current || geolocationGenerationRef.current !== generation) {
            return;
          }
          dispatch(setCoords(null));
          setLocationStatus('denied');
        },
        GEOLOCATION_OPTIONS,
      );
    } catch {
      if (mountedRef.current && geolocationGenerationRef.current === generation) {
        dispatch(setCoords(null));
        setLocationStatus('denied');
      }
    }
  }, [dispatch]);

  useEffect(() => {
    mountedRef.current = true;
    requestLocation();
    return () => {
      mountedRef.current = false;
      geolocationGenerationRef.current += 1;
    };
  }, [requestLocation]);

  const coords = calendar.coords;
  useEffect(() => {
    if (!coords) {
      return;
    }
    dispatch(loadCalendar());
  }, [dispatch, calendar.month, coords, calendar.radiusKm]);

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
  const locationReady = locationStatus === 'ready' && coords !== null;
  const radiusProgress = ((calendar.radiusKm - CALENDAR_MIN_RADIUS_KM) / (CALENDAR_MAX_RADIUS_KM - CALENDAR_MIN_RADIUS_KM)) * 100;

  return (
    <div className="calendar-page" data-testid="calendar-page">
      <header className="calendar-page__header">
        <div className="calendar-page__heading">
          <h1 className="calendar-page__title" data-cy="calendar-title">
            <Translate contentKey="mfgCalendar.title" />
          </h1>
        </div>
        <nav className="calendar-nav" aria-label={translate('mfgCalendar.title') as string}>
          <div className="calendar-nav__stepper">
            <button
              type="button"
              className="btn btn-sm btn-outline-secondary calendar-nav__button calendar-nav__button--prev"
              data-cy="calendar-prev"
              aria-label={translate('mfgCalendar.previousMonth') as string}
              onClick={handlePreviousMonth}
            >
              <span className="calendar-nav__chevron" aria-hidden="true">
                ‹
              </span>
              <span className="calendar-nav__button-label">{translate('mfgCalendar.previousMonth')}</span>
            </button>
            <h2 className="calendar-nav__month" data-cy="calendar-month-title">
              {monthTitle}
            </h2>
            <button
              type="button"
              className="btn btn-sm btn-outline-secondary calendar-nav__button calendar-nav__button--next"
              data-cy="calendar-next"
              aria-label={translate('mfgCalendar.nextMonth') as string}
              onClick={handleNextMonth}
            >
              <span className="calendar-nav__button-label">{translate('mfgCalendar.nextMonth')}</span>
              <span className="calendar-nav__chevron" aria-hidden="true">
                ›
              </span>
            </button>
          </div>
          <button
            type="button"
            className="btn btn-sm btn-primary calendar-nav__button calendar-nav__today"
            data-cy="calendar-today"
            aria-label={translate('mfgCalendar.today') as string}
            onClick={handleToday}
          >
            {translate('mfgCalendar.today')}
          </button>
        </nav>
      </header>

      {locationStatus === 'locating' ? (
        <p className="calendar-state calendar-state--location" role="status" data-cy="calendar-location-loading">
          {translate('mfgCalendar.location.locating')}
        </p>
      ) : !locationReady ? (
        <div className="calendar-location-needed" data-cy="calendar-location-needed">
          <div className="calendar-location-needed__message" role="status">
            <p className="calendar-location-needed__title">{translate('mfgCalendar.location.needed')}</p>
            <p className="calendar-location-needed__hint">{translate('mfgCalendar.location.hint')}</p>
          </div>
          <button
            type="button"
            className="btn btn-sm btn-outline-primary calendar-location-needed__retry"
            data-cy="calendar-location-retry"
            onClick={requestLocation}
          >
            {translate('mfgCalendar.location.retry')}
          </button>
        </div>
      ) : (
        <>
          <section className="calendar-filters" data-cy="calendar-filters">
            <div className="calendar-filters__radius">
              <div className="calendar-filters__radius-head">
                <label className="calendar-filters__label" htmlFor="mfg-calendar-radius">
                  {translate('mfgCalendar.filters.radiusLabel')}
                </label>
                <output className="calendar-filters__radius-value" htmlFor="mfg-calendar-radius" data-cy="calendar-radius-value">
                  {translate('mfgCalendar.filters.radiusKm', { km: calendar.radiusKm })}
                </output>
              </div>
              <input
                id="mfg-calendar-radius"
                type="range"
                className="form-range calendar-filters__radius-slider"
                min={CALENDAR_MIN_RADIUS_KM}
                max={CALENDAR_MAX_RADIUS_KM}
                step={1}
                value={calendar.radiusKm}
                data-cy="calendar-radius"
                aria-valuetext={translate('mfgCalendar.filters.radiusKm', { km: calendar.radiusKm }) as string}
                style={{ '--calendar-radius-progress': `${radiusProgress}%` } as React.CSSProperties}
                onChange={handleRadiusChange}
              />
              <div className="calendar-filters__radius-scale">
                <span>{translate('mfgCalendar.filters.radiusKm', { km: CALENDAR_MIN_RADIUS_KM })}</span>
                <span>{translate('mfgCalendar.filters.radiusKm', { km: CALENDAR_MAX_RADIUS_KM })}</span>
              </div>
            </div>
          </section>

          {calendar.occasionError ? (
            <div className="alert alert-danger calendar-page__occasion-error" role="alert" data-cy="occasion-error">
              <Translate contentKey="mfgCalendar.occasions.saveFailed" />
            </div>
          ) : null}

          {calendar.loading ? (
            <p className="calendar-state calendar-state--loading" role="status" data-cy="calendar-loading">
              {translate('mfgCalendar.loading')}
            </p>
          ) : null}

          {calendar.error ? (
            <div className="alert alert-danger calendar-state calendar-state--error" role="alert" data-cy="calendar-error">
              <span>{translate('mfgCalendar.error')}</span>{' '}
              <button
                type="button"
                className="btn btn-sm btn-outline-danger"
                data-cy="calendar-retry"
                onClick={() => dispatch(loadCalendar())}
              >
                {translate('mfgCalendar.retry')}
              </button>
            </div>
          ) : null}

          {data ? (
            <>
              <section className="calendar-panel calendar-seasons" data-cy="calendar-seasons">
                <div className="calendar-panel__head">
                  <h2 className="calendar-panel__heading" data-cy="seasons-heading">
                    <Translate contentKey="mfgCalendar.seasons.title" />
                  </h2>
                </div>
                {data.seasons.length === 0 ? (
                  <p className="calendar-panel__empty" data-cy="seasons-empty">
                    {translate('mfgCalendar.seasons.empty')}
                  </p>
                ) : (
                  <ul className="calendar-seasons__list">
                    {data.seasons.map(season => (
                      <li key={season.id} className="calendar-seasons__item" data-cy={`season-${season.key}`}>
                        <div className="calendar-seasons__item-head">
                          <span className="calendar-season__name" data-cy={`season-name-${season.key}`}>
                            {localizedSeasonName(season.nameEn, season.nameAr, locale, season.key)}
                          </span>
                          {season.lastVerifiedAt ? (
                            <span className="calendar-season__verified" data-cy={`season-verified-${season.key}`}>
                              {translate('mfgCalendar.seasons.verified', { date: clean(season.lastVerifiedAt).slice(0, 10) })}
                            </span>
                          ) : null}
                        </div>
                        <span className="calendar-season__dates">
                          {clean(season.startDate).slice(0, 10)} – {clean(season.endDate).slice(0, 10)}
                        </span>
                        <div className="calendar-seasons__item-foot">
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
                        </div>
                      </li>
                    ))}
                  </ul>
                )}
              </section>

              <div className="calendar-panel calendar-occasions-head">
                <h2 className="calendar-panel__heading" data-cy="occasions-heading">
                  <Translate contentKey="mfgCalendar.occasions.title" />
                </h2>
                <button
                  type="button"
                  className="btn btn-primary btn-sm calendar-occasions-head__add"
                  data-cy="occasion-add"
                  onClick={openAddForm}
                >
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
                <div className="calendar-panel__head">
                  <h2 className="calendar-panel__heading" data-cy="offers-heading">
                    <Translate contentKey="mfgCalendar.offers.title" />
                  </h2>
                </div>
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
        </>
      )}
    </div>
  );
};

export default CalendarPage;
