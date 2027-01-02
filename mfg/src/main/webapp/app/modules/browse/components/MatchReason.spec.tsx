import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { OfferMatch } from '../api/types';
import MatchReason from './MatchReason';

const makeMatch = (overrides: Partial<OfferMatch> = {}): OfferMatch => ({
  method: 'BRANCH',
  reasonCode: 'BRANCH_MATCH',
  confidence: 0.92,
  restriction: 'BRANCH',
  ...overrides,
});

const renderReason = (match: OfferMatch | null | undefined, locale = 'en') => {
  render(<MatchReason match={match} locale={locale} />);
  return screen.queryByTestId('match-reason-text')?.textContent ?? null;
};

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('MatchReason', () => {
  it('renders Nearby LuLu for BRANCH, Lulu brand match for BRAND, Product match at nearby store for PRODUCT modes and Riyadh city offer for CITY', () => {
    expect(renderReason(makeMatch({ method: 'BRANCH', anchor: { type: 'BRANCH', nameEn: 'LuLu', source: 'INTERNAL' } }))).toBe(
      'Nearby LuLu',
    );
    cleanup();

    expect(renderReason(makeMatch({ method: 'BRAND', anchor: { type: 'BUSINESS', nameEn: 'Lulu', source: 'INTERNAL' } }))).toBe(
      'Lulu brand match',
    );
    cleanup();

    for (const method of ['PRODUCT_EXACT', 'WEBSITE', 'PRODUCT_CATEGORY'] as const) {
      expect(renderReason(makeMatch({ method, confidence: 0.9, anchor: null }))).toBe('Product match at nearby store');
      cleanup();
    }

    expect(renderReason(makeMatch({ method: 'KEYWORD', confidence: 0.2, anchor: null }))).toBe('Possible keyword match');
    cleanup();

    expect(
      renderReason(makeMatch({ method: 'CITY', restriction: 'CITY', anchor: { type: 'CITY', nameEn: 'Riyadh', source: 'CITY' } })),
    ).toBe('Riyadh city offer');
  });

  it('localizes the match phrase and anchor name for ar-ly', () => {
    TranslatorContext.setLocale('ar-ly');
    const arabicName = '\u0644\u0648\u0644\u0648';

    const branchText = renderReason(
      makeMatch({ method: 'BRANCH', anchor: { type: 'BRANCH', nameEn: 'LuLu', nameAr: arabicName, source: 'INTERNAL' } }),
      'ar-ly',
    );
    expect(branchText).toBe(translate('mfgBrowse.match.nearbyPlace', { name: arabicName }));
    expect(branchText).not.toBe('Nearby LuLu');
    cleanup();

    const brandText = renderReason(
      makeMatch({ method: 'BRAND', anchor: { type: 'BUSINESS', nameEn: 'Lulu', nameAr: arabicName, source: 'INTERNAL' } }),
      'ar-ly',
    );
    expect(brandText).toBe(translate('mfgBrowse.match.nearbyBrand', { name: arabicName }));
    expect(brandText).not.toBe('Lulu brand match');
    cleanup();

    const keywordText = renderReason(makeMatch({ method: 'KEYWORD', confidence: 0.2, anchor: null }), 'ar-ly');
    expect(keywordText).toBe(translate('mfgBrowse.match.keyword'));
    expect(keywordText).not.toBe('Possible keyword match');
  });

  it('falls back to the product phrase when a brand/place anchor has no name and renders nothing for unmatched offers', () => {
    expect(renderReason(makeMatch({ method: 'BRAND', anchor: null }))).toBe('Product match at nearby store');
    cleanup();

    expect(renderReason(makeMatch({ method: 'BRANCH', anchor: { type: 'BRANCH', source: 'INTERNAL' } }))).toBe(
      'Product match at nearby store',
    );
    cleanup();

    expect(renderReason(makeMatch({ method: 'NONE', restriction: 'NONE' }))).toBeNull();
    expect(screen.queryByTestId('match-reason')).toBeNull();
    cleanup();

    expect(renderReason(null)).toBeNull();
    expect(renderReason(undefined)).toBeNull();
  });

  it('shows lower-confidence label for PRODUCT_CATEGORY and distance formatting', () => {
    render(
      <MatchReason
        match={makeMatch({
          method: 'PRODUCT_CATEGORY',
          confidence: 0.6,
          anchor: { type: 'BRANCH', nameEn: 'Store', source: 'INTERNAL' },
          distanceMetres: 820,
        })}
        locale="en"
      />,
    );

    expect(screen.getByTestId('match-reason-text').textContent).toBe('Product match at nearby store');
    expect(screen.getByTestId('match-lower-confidence').textContent).toBe('Possible match based on category');
    expect(screen.getByTestId('match-distance').textContent).toBe('820 m away');
    cleanup();

    render(
      <MatchReason
        match={makeMatch({
          method: 'PRODUCT_EXACT',
          confidence: 0.55,
          anchor: null,
          distanceMetres: 1200,
        })}
        locale="en"
      />,
    );
    expect(screen.getByTestId('match-lower-confidence')).toBeTruthy();
    expect(screen.getByTestId('match-distance').textContent).toBe('1.2 km away');
    cleanup();

    render(
      <MatchReason
        match={makeMatch({
          method: 'BRANCH',
          confidence: 0.95,
          anchor: { type: 'BRANCH', nameEn: 'LuLu', source: 'INTERNAL' },
          distanceMetres: 1200,
        })}
        locale="en"
      />,
    );
    expect(screen.queryByTestId('match-lower-confidence')).toBeNull();
    expect(screen.getByTestId('match-distance').textContent).toBe('1.2 km away');
  });

  it('renders OSM attribution link only when anchor source is OSM', () => {
    render(
      <MatchReason
        match={makeMatch({ method: 'BRANCH', anchor: { type: 'BRANCH', nameEn: 'LuLu', source: 'OSM' }, distanceMetres: 300 })}
        locale="en"
      />,
    );

    const link = screen.getByTestId('osm-attribution') as HTMLAnchorElement;
    expect(link.tagName).toBe('A');
    expect(link.getAttribute('href')).toBe('https://www.openstreetmap.org/copyright');
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
    expect(link.textContent).toBe('\u00a9 OpenStreetMap contributors');
    cleanup();

    render(
      <MatchReason match={makeMatch({ method: 'BRANCH', anchor: { type: 'BRANCH', nameEn: 'LuLu', source: 'INTERNAL' } })} locale="en" />,
    );
    expect(screen.queryByTestId('osm-attribution')).toBeNull();
    cleanup();

    render(<MatchReason match={makeMatch({ method: 'CITY', anchor: { type: 'CITY', nameEn: 'Riyadh', source: 'CITY' } })} locale="en" />);
    expect(screen.queryByTestId('osm-attribution')).toBeNull();
  });
});
