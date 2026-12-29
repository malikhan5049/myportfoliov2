import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import LocationFallbackNotice from './LocationFallbackNotice';

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('LocationFallbackNotice', () => {
  it('shows the approximate area notice and retries geolocation', () => {
    const onRetry = vi.fn();
    render(<LocationFallbackNotice onRetry={onRetry} />);

    const notice = screen.getByTestId('location-fallback-notice');
    expect(notice.textContent).toContain(translate('mfgBrowse.location.fallback') as string);
    expect(notice.textContent).toContain('Approximate area — showing offers near Riyadh');

    const retry = screen.getByRole('button', { name: translate('mfgBrowse.location.useMyLocation') as string });
    fireEvent.click(retry);

    expect(onRetry).toHaveBeenCalledTimes(1);
  });
});
