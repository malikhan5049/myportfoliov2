import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import { CITY_REGISTRY } from '../cities';
import LocationPicker, { type LocationPickerProps } from './LocationPicker';

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const cityOptions = (): HTMLElement[] => [...document.querySelectorAll<HTMLElement>('[data-cy^="city-option-"]')];

const renderPicker = (props: Partial<LocationPickerProps> = {}) => {
  const onSelectCity = vi.fn();
  const onUseMyLocation = vi.fn();
  const result = render(<LocationPicker city="RIYADH" onSelectCity={onSelectCity} onUseMyLocation={onUseMyLocation} {...props} />);
  return { onSelectCity, onUseMyLocation, ...result };
};

const typeQuery = (value: string) => {
  fireEvent.change(byCy('city-search'), { target: { value } });
};

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  vi.restoreAllMocks();
  TranslatorContext.setLocale('en');
});

describe('LocationPicker', () => {
  it('renders the search input, all registry cities and marks the selected city', () => {
    renderPicker();

    expect(byCy('location-picker')).toBeTruthy();
    const search = byCy('city-search');
    expect(search.getAttribute('aria-label')).toBe(translate('mfgBrowse.location.searchCitiesLabel'));
    expect(search.getAttribute('placeholder')).toBe(translate('mfgBrowse.location.searchCitiesPlaceholder'));

    expect(CITY_REGISTRY).toHaveLength(23);
    expect(cityOptions()).toHaveLength(23);
    for (const entry of CITY_REGISTRY) {
      expect(byCy(`city-option-${entry.key.toLowerCase()}`)).toBeTruthy();
    }
    expect(byCy('city-option-riyadh').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('city-option-khobar').getAttribute('aria-pressed')).toBe('false');
    expect(cityOptions().filter(option => option.getAttribute('aria-pressed') === 'true')).toHaveLength(1);
  });

  it('calls the geolocation callback from the use my location button', () => {
    const { onUseMyLocation } = renderPicker();

    fireEvent.click(byCy('use-my-location'));

    expect(onUseMyLocation).toHaveBeenCalledTimes(1);
  });

  it('filters cities by English name, key or Arabic name', () => {
    renderPicker();

    typeQuery('mecc');
    expect(cityOptions().map(option => option.getAttribute('data-cy'))).toEqual(['city-option-mecca']);
    expect(byCy('city-option-mecca').textContent).toBe(translate('mfgBrowse.city.mecca'));

    typeQuery('مكة');
    expect(cityOptions().map(option => option.getAttribute('data-cy'))).toEqual(['city-option-mecca']);

    typeQuery('khamis');
    expect(cityOptions().map(option => option.getAttribute('data-cy'))).toEqual(['city-option-khamis_mushait']);

    typeQuery('JEDDAH');
    expect(cityOptions().map(option => option.getAttribute('data-cy'))).toEqual(['city-option-jeddah']);
  });

  it('shows the no-match message and no city buttons when nothing matches', () => {
    renderPicker();

    typeQuery('zzzz');

    expect(screen.getByText(translate('mfgBrowse.location.noCitiesMatch') as string)).toBeTruthy();
    expect(cityOptions()).toHaveLength(0);
  });

  it('selects a city option through the callback', () => {
    const { onSelectCity } = renderPicker();

    fireEvent.click(byCy('city-option-mecca'));

    expect(onSelectCity).toHaveBeenCalledWith('MECCA');
  });
});
