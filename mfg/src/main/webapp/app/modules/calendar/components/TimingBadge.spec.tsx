import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, render } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import localeReducer, { updateLocale } from 'app/shared/reducers/locale';

import arCalendar from '../../../../i18n/ar-ly/mfgCalendar.json';
import enCalendar from '../../../../i18n/en/mfgCalendar.json';
import type { TimingAnswerView } from '../../browse/api/types';
import { TimingBadge } from './TimingBadge';

const baseTiming: TimingAnswerView = {
  offerId: 7,
  answer: 'BUY_NOW',
  waitUntil: null,
  reasonCode: 'OFFER_WINDOW_CURRENT',
  seasonKey: null,
  seasonNameEn: null,
  seasonNameAr: null,
  confidence: 'HIGH',
  evaluatedOn: '2027-02-01',
};

const renderBadge = (timing: TimingAnswerView, locale = 'en') => {
  const store = configureStore({ reducer: { locale: localeReducer } });
  if (locale !== 'en') {
    store.dispatch(updateLocale(locale));
  }
  return render(
    <Provider store={store}>
      <TimingBadge timing={timing} className="custom-timing" />
    </Provider>,
  );
};

const badge = (): HTMLElement => {
  const element = document.querySelector('[data-cy="timing-badge"]');
  if (!element) {
    throw new Error('Missing timing-badge');
  }
  return element as HTMLElement;
};

beforeEach(() => {
  TranslatorContext.registerTranslations('en', { ...enCalendar });
  TranslatorContext.registerTranslations('ar-ly', { ...arCalendar });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('TimingBadge', () => {
  it('renders the buy-now answer, reason and confidence', () => {
    renderBadge(baseTiming);

    const element = badge();
    expect(element.className).toContain('custom-timing');
    expect(element.getAttribute('data-answer')).toBe('BUY_NOW');
    expect(element.getAttribute('data-confidence')).toBe('HIGH');
    expect(element.textContent).toContain(translate('mfgCalendar.timing.answer.buyNow'));
    expect(element.textContent).toContain(translate('mfgCalendar.timing.reason.OFFER_WINDOW_CURRENT'));
    expect(element.textContent).toContain(translate('mfgCalendar.timing.confidence.HIGH'));
  });

  it('renders the unknown answer with the no-signal reason and low confidence', () => {
    renderBadge({ ...baseTiming, answer: 'UNKNOWN', reasonCode: 'NO_SIGNAL', confidence: 'LOW' });

    const element = badge();
    expect(element.getAttribute('data-answer')).toBe('UNKNOWN');
    expect(element.textContent).toContain(translate('mfgCalendar.timing.answer.unknown'));
    expect(element.textContent).toContain(translate('mfgCalendar.timing.reason.NO_SIGNAL'));
    expect(element.textContent).toContain(translate('mfgCalendar.timing.confidence.LOW'));
  });

  it('renders wait-until with the interpolated date and the localized season name in english', () => {
    renderBadge({
      ...baseTiming,
      answer: 'WAIT_UNTIL',
      waitUntil: '2027-02-05',
      reasonCode: 'SALE_SEASON_UPCOMING',
      seasonKey: 'ramadan',
      seasonNameEn: 'Ramadan',
      seasonNameAr: 'رمضان',
      confidence: 'MEDIUM',
    });

    const element = badge();
    expect(element.textContent).toContain(translate('mfgCalendar.timing.answer.waitUntil', { date: '2027-02-05' }));
    expect(element.textContent).toContain(translate('mfgCalendar.timing.reason.SALE_SEASON_UPCOMING', { season: 'Ramadan' }));
    expect(element.textContent).toContain(translate('mfgCalendar.timing.confidence.MEDIUM'));
  });

  it('renders the arabic labels and the arabic season name under ar-ly', () => {
    renderBadge(
      {
        ...baseTiming,
        answer: 'WAIT_UNTIL',
        waitUntil: '2027-02-05',
        reasonCode: 'SALE_SEASON_UPCOMING',
        seasonKey: 'ramadan',
        seasonNameEn: 'Ramadan',
        seasonNameAr: 'رمضان',
        confidence: 'MEDIUM',
      },
      'ar-ly',
    );

    const element = badge();
    expect(element.textContent).toContain(translate('mfgCalendar.timing.answer.waitUntil', { date: '2027-02-05' }));
    expect(element.textContent).toContain(translate('mfgCalendar.timing.reason.SALE_SEASON_UPCOMING', { season: 'رمضان' }));
    expect(element.textContent).toContain('رمضان');
    expect(element.textContent).not.toContain('Ramadan');
    expect(element.textContent).toContain(translate('mfgCalendar.timing.confidence.MEDIUM'));
    expect(element.textContent).not.toContain('mfgCalendar.');
  });

  it('renders the active season reason with the season name', () => {
    renderBadge({
      ...baseTiming,
      answer: 'BUY_NOW',
      reasonCode: 'SALE_SEASON_ACTIVE',
      seasonKey: 'ramadan',
      seasonNameEn: 'Ramadan',
      seasonNameAr: 'رمضان',
      confidence: 'HIGH',
    });

    expect(badge().textContent).toContain(translate('mfgCalendar.timing.reason.SALE_SEASON_ACTIVE', { season: 'Ramadan' }));
  });

  it('renders the offer window next reason', () => {
    renderBadge({ ...baseTiming, reasonCode: 'OFFER_WINDOW_NEXT' });

    expect(badge().textContent).toContain(translate('mfgCalendar.timing.reason.OFFER_WINDOW_NEXT'));
  });
});
