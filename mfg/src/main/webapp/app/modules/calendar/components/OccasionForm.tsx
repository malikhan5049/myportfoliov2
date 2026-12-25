import 'app/config/dayjs';

import React, { useState } from 'react';
import { useSelector } from 'react-redux';
import { translate } from 'react-jhipster';
import dayjs from 'dayjs';

import { useAppDispatch } from 'app/config/store';

import { CITY_REGISTRY } from '../../browse/cities';
import type { OccasionRequest, OccasionView } from '../api/types';
import { saveOccasion } from '../store/calendar-slice';

const TITLE_MAX_LENGTH = 160;

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

const isValidIsoDate = (value: string): boolean => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return false;
  }
  const parsed = dayjs(value);
  return parsed.isValid() && parsed.format('YYYY-MM-DD') === value;
};

const matchCityName = (city?: string | null): string => {
  const normalized = clean(city).toLowerCase();
  if (!normalized) {
    return '';
  }
  const match = CITY_REGISTRY.find(entry => entry.nameEn.toLowerCase() === normalized || entry.key.toLowerCase() === normalized);
  return match ? match.nameEn : '';
};

export interface OccasionFormProps {
  occasion?: OccasionView | null;
  defaultDate?: string;
  onSaved: () => void;
  onCancel: () => void;
}

export const OccasionForm = ({ occasion, defaultDate, onSaved, onCancel }: OccasionFormProps) => {
  const dispatch = useAppDispatch();
  const saving = useSelector<{ calendar?: { savingOccasion?: boolean } }, boolean>(state => Boolean(state.calendar?.savingOccasion));

  const [title, setTitle] = useState(occasion?.title ?? '');
  const [date, setDate] = useState(occasion?.date ?? defaultDate ?? '');
  const [city, setCity] = useState(matchCityName(occasion?.city));
  const [budget, setBudget] = useState(
    occasion?.budgetAmount !== null && occasion?.budgetAmount !== undefined ? String(occasion.budgetAmount) : '',
  );
  const [validationKey, setValidationKey] = useState<string | null>(null);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmedTitle = title.trim();
    if (!trimmedTitle) {
      setValidationKey('mfgCalendar.occasions.form.titleRequired');
      return;
    }
    if (trimmedTitle.length > TITLE_MAX_LENGTH) {
      setValidationKey('mfgCalendar.occasions.form.titleTooLong');
      return;
    }
    const normalizedDate = date.trim();
    if (!isValidIsoDate(normalizedDate)) {
      setValidationKey('mfgCalendar.occasions.form.dateInvalid');
      return;
    }
    const budgetText = budget.trim();
    let budgetAmount: number | null = null;
    if (budgetText !== '') {
      const parsedBudget = Number(budgetText);
      if (!Number.isFinite(parsedBudget) || parsedBudget < 0) {
        setValidationKey('mfgCalendar.occasions.form.budgetInvalid');
        return;
      }
      budgetAmount = parsedBudget;
    }

    setValidationKey(null);
    const request: OccasionRequest = {
      title: trimmedTitle,
      date: normalizedDate,
      city: city ? city : null,
      budgetAmount,
    };
    const result = await dispatch(saveOccasion({ id: occasion?.id, request }));
    if (saveOccasion.fulfilled.match(result)) {
      onSaved();
    }
  };

  const formLabel = occasion ? translate('mfgCalendar.occasions.edit') : translate('mfgCalendar.occasions.add');

  return (
    <form className="calendar-occasion-form" data-cy="occasion-form" onSubmit={handleSubmit} noValidate aria-label={formLabel as string}>
      <div className="calendar-occasion-form__field">
        <label htmlFor="calendar-occasion-title">{translate('mfgCalendar.occasions.form.title')}</label>
        <input
          id="calendar-occasion-title"
          name="title"
          type="text"
          className="form-control"
          data-cy="occasion-title-input"
          aria-label={translate('mfgCalendar.occasions.form.title') as string}
          value={title}
          onChange={event => setTitle(event.target.value)}
        />
      </div>

      <div className="calendar-occasion-form__field">
        <label htmlFor="calendar-occasion-date">{translate('mfgCalendar.occasions.form.date')}</label>
        <input
          id="calendar-occasion-date"
          name="date"
          type="date"
          className="form-control"
          data-cy="occasion-date-input"
          aria-label={translate('mfgCalendar.occasions.form.date') as string}
          value={date}
          onChange={event => setDate(event.target.value)}
        />
      </div>

      <div className="calendar-occasion-form__field">
        <label htmlFor="calendar-occasion-city">{translate('mfgCalendar.occasions.form.city')}</label>
        <select
          id="calendar-occasion-city"
          name="city"
          className="form-select"
          data-cy="occasion-city-select"
          aria-label={translate('mfgCalendar.occasions.form.city') as string}
          value={city}
          onChange={event => setCity(event.target.value)}
        >
          <option value="">{translate('mfgCalendar.occasions.form.noCity')}</option>
          {CITY_REGISTRY.map(entry => (
            <option key={entry.key} value={entry.nameEn}>
              {translate(entry.labelKey)}
            </option>
          ))}
        </select>
      </div>

      <div className="calendar-occasion-form__field">
        <label htmlFor="calendar-occasion-budget">{translate('mfgCalendar.occasions.form.budget')}</label>
        <input
          id="calendar-occasion-budget"
          name="budget"
          type="number"
          min="0"
          step="0.01"
          className="form-control"
          data-cy="occasion-budget-input"
          aria-label={translate('mfgCalendar.occasions.form.budget') as string}
          value={budget}
          onChange={event => setBudget(event.target.value)}
        />
      </div>

      {validationKey ? (
        <p className="calendar-occasion-form__error" role="alert" data-cy="occasion-form-error">
          {translate(validationKey)}
        </p>
      ) : null}

      <div className="calendar-occasion-form__actions">
        <button type="submit" className="btn btn-primary" data-cy="occasion-save" disabled={saving}>
          {translate('mfgCalendar.occasions.form.save')}
        </button>
        <button type="button" className="btn btn-outline-secondary" data-cy="occasion-cancel" onClick={onCancel}>
          {translate('mfgCalendar.occasions.form.cancel')}
        </button>
      </div>
    </form>
  );
};

export default OccasionForm;
