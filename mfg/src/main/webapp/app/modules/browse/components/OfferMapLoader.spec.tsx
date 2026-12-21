import React, { Suspense } from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import { createLazyOfferMap } from './OfferMapLoader';

const renderLazy = (Lazy: ReturnType<typeof createLazyOfferMap>) =>
  render(
    <Suspense fallback={<div data-cy="map-loading">Loading</div>}>
      <Lazy offers={[]} centre={{ lat: 24.7, lon: 46.7 }} locale="en" onOpen={vi.fn()} />
    </Suspense>,
  );

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('createLazyOfferMap', () => {
  it('renders the translated unavailable fallback when the loader rejects', async () => {
    const Lazy = createLazyOfferMap(() => Promise.reject(new Error('chunk load failed')));

    renderLazy(Lazy);

    await waitFor(() => expect(document.querySelector('[data-cy="offer-map-unavailable"]')).toBeTruthy());
    const unavailable = document.querySelector('[data-cy="offer-map-unavailable"]') as HTMLElement;
    expect(document.querySelector('[data-cy="offer-map"]')).toBeTruthy();
    expect(unavailable.textContent).toBe(translate('mfgBrowse.map.unavailable'));
    expect(unavailable.getAttribute('role')).toBe('status');
    expect(unavailable.classList.contains('alert')).toBe(true);
  });

  it('renders the resolved component when the loader succeeds', async () => {
    const Resolved = () => <div data-cy="resolved-offer-map">Resolved map</div>;
    const Lazy = createLazyOfferMap(() => Promise.resolve({ default: Resolved }));

    renderLazy(Lazy);

    await waitFor(() => expect(document.querySelector('[data-cy="resolved-offer-map"]')).toBeTruthy());
    expect(document.querySelector('[data-cy="offer-map-unavailable"]')).toBeNull();
  });
});
