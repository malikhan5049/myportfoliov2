import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arCategory from '../../../../i18n/ar-ly/mfg-offerCategory.json';
import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enCategory from '../../../../i18n/en/mfg-offerCategory.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { OfferSummary } from '../api/types';
import ResultCard from './ResultCard';

const makeOffer = (overrides: Partial<OfferSummary> = {}): OfferSummary => ({
  id: 1,
  offerKey: 'offer-1',
  titleEn: 'Coffee deal',
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: 'https://example.test/offer-1',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  ...overrides,
});

const originalClipboardDescriptor = Object.getOwnPropertyDescriptor(navigator, 'clipboard');

const byCy = (cy: string): HTMLElement | null => document.querySelector(`[data-cy="${cy}"]`) as HTMLElement | null;

const stubClipboard = (writeText: (text: string) => Promise<void>) => {
  Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
};

const clickWithoutNavigation = (element: HTMLElement) => {
  const preventNavigation = (event: Event) => event.preventDefault();
  document.addEventListener('click', preventNavigation, true);
  try {
    fireEvent.click(element);
  } finally {
    document.removeEventListener('click', preventNavigation, true);
  }
};

beforeEach(() => {
  TranslatorContext.registerTranslations('en', { ...enBrowse, ...enCategory });
  TranslatorContext.registerTranslations('ar-ly', { ...arBrowse, ...arCategory });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  if (originalClipboardDescriptor) {
    Object.defineProperty(navigator, 'clipboard', originalClipboardDescriptor);
  } else {
    Reflect.deleteProperty(navigator, 'clipboard');
  }
  vi.restoreAllMocks();
});

describe('ResultCard', () => {
  it('renders the translated category label', () => {
    render(<ResultCard offer={makeOffer({ category: 'GROCERY' })} locale="en" onOpen={vi.fn()} />);

    expect(byCy('offer-category')?.textContent).toBe(translate('mfgApp.OfferCategory.GROCERY'));
  });

  it('shows the promo code and copies it without opening the card', () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    stubClipboard(writeText);
    const onOpen = vi.fn();

    render(<ResultCard offer={makeOffer({ promoCode: 'SAVE25' })} locale="en" onOpen={onOpen} />);

    expect(byCy('offer-code')?.textContent).toBe('SAVE25');
    expect(byCy('offer-code-copied')).toBeNull();
    const copyButton = byCy('offer-code-copy') as HTMLButtonElement;
    expect(copyButton.getAttribute('aria-label')).toBe(translate('mfgBrowse.offer.copyCodeAria', { code: 'SAVE25' }));

    fireEvent.click(copyButton);

    expect(writeText).toHaveBeenCalledWith('SAVE25');
    expect(byCy('offer-code-copied')?.textContent).toBe(translate('mfgBrowse.offer.copied'));
    expect(onOpen).not.toHaveBeenCalled();
  });

  it('handles a missing clipboard when copying the code', () => {
    Object.defineProperty(navigator, 'clipboard', { value: undefined, configurable: true });
    const onOpen = vi.fn();

    render(<ResultCard offer={makeOffer({ promoCode: 'NOCOPY' })} locale="en" onOpen={onOpen} />);

    expect(() => fireEvent.click(byCy('offer-code-copy') as HTMLElement)).not.toThrow();
    expect(byCy('offer-code-copied')?.textContent).toBe(translate('mfgBrowse.offer.copied'));
    expect(onOpen).not.toHaveBeenCalled();
  });

  it('ignores a rejected clipboard write when copying the code', async () => {
    const writeText = vi.fn().mockRejectedValue(new Error('denied'));
    stubClipboard(writeText);
    const onOpen = vi.fn();

    render(<ResultCard offer={makeOffer({ promoCode: 'REJECT' })} locale="en" onOpen={onOpen} />);

    fireEvent.click(byCy('offer-code-copy') as HTMLElement);
    await Promise.resolve();

    expect(writeText).toHaveBeenCalledWith('REJECT');
    expect(byCy('offer-code-copied')?.textContent).toBe(translate('mfgBrowse.offer.copied'));
    expect(onOpen).not.toHaveBeenCalled();
  });

  it('renders source credit with sourceName and does not open the card when clicked', () => {
    const onOpen = vi.fn();

    render(
      <ResultCard
        offer={makeOffer({ sourceUrl: 'https://offers.example.test/deal/1', sourceName: 'Offers Today' })}
        locale="en"
        onOpen={onOpen}
      />,
    );

    const credit = byCy('offer-source-credit') as HTMLAnchorElement;
    expect(credit.tagName).toBe('A');
    expect(credit.getAttribute('href')).toBe('https://offers.example.test/deal/1');
    expect(credit.getAttribute('target')).toBe('_blank');
    expect(credit.getAttribute('rel')).toBe('noopener noreferrer');
    expect(credit.textContent).toBe(translate('mfgBrowse.offer.sourceCredit', { source: 'Offers Today' }));

    clickWithoutNavigation(credit);
    expect(onOpen).not.toHaveBeenCalled();
  });

  it('falls back to the source hostname when sourceName is absent', () => {
    render(
      <ResultCard offer={makeOffer({ sourceUrl: 'https://www.example.test/offer-1', sourceName: null })} locale="en" onOpen={vi.fn()} />,
    );

    expect(byCy('offer-source-credit')?.textContent).toBe(translate('mfgBrowse.offer.sourceCredit', { source: 'www.example.test' }));
  });

  it('renders source credit as text when no sourceUrl is present', () => {
    const onOpen = vi.fn();

    render(<ResultCard offer={makeOffer({ sourceUrl: '', sourceName: 'RSS Feed' })} locale="en" onOpen={onOpen} />);

    const credit = byCy('offer-source-credit') as HTMLElement;
    expect(credit.tagName).toBe('SPAN');
    expect(credit.textContent).toBe(translate('mfgBrowse.offer.sourceCredit', { source: 'RSS Feed' }));

    fireEvent.click(credit);
    expect(onOpen).not.toHaveBeenCalled();
  });

  it('shows affiliate disclosure and outbound merchant link without opening the card for affiliate offers', () => {
    const onOpen = vi.fn();

    render(
      <ResultCard
        offer={makeOffer({ id: 7, affiliateDisclosure: true, affiliateProgram: 'Retailer Network' })}
        locale="en"
        onOpen={onOpen}
      />,
    );

    const disclosure = byCy('offer-affiliate-disclosure') as HTMLElement;
    expect(disclosure).toBeTruthy();
    expect(disclosure.textContent).toBe(translate('mfgBrowse.offer.affiliateDisclosure'));

    const link = byCy('offer-affiliate-link') as HTMLAnchorElement;
    expect(link.tagName).toBe('A');
    expect(link.getAttribute('href')).toBe('/services/mfg/api/public/offers/7/out');
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
    expect(link.textContent).toBe(translate('mfgBrowse.offer.viewAtMerchant'));

    clickWithoutNavigation(link);
    expect(onOpen).not.toHaveBeenCalled();

    fireEvent.keyDown(link, { key: 'Enter' });
    expect(onOpen).not.toHaveBeenCalled();
  });

  it('treats an offer with only an affiliateProgram as affiliate', () => {
    render(
      <ResultCard
        offer={makeOffer({ id: 8, affiliateDisclosure: false, affiliateProgram: 'Partner Feed' })}
        locale="en"
        onOpen={vi.fn()}
      />,
    );

    expect(byCy('offer-affiliate-disclosure')).toBeTruthy();
    expect((byCy('offer-affiliate-link') as HTMLAnchorElement).getAttribute('href')).toBe('/services/mfg/api/public/offers/8/out');
  });

  it('does not show affiliate disclosure or outbound link for non-affiliate offers', () => {
    render(
      <ResultCard
        offer={makeOffer({ id: 9, affiliateDisclosure: false, affiliateProgram: null, sourceName: 'RSS Feed' })}
        locale="en"
        onOpen={vi.fn()}
      />,
    );

    expect(byCy('offer-affiliate-disclosure')).toBeNull();
    expect(byCy('offer-affiliate-link')).toBeNull();
    expect(byCy('offer-source-credit')?.textContent).toBe(translate('mfgBrowse.offer.sourceCredit', { source: 'RSS Feed' }));
  });

  it('renders the card when promo code and source attribution fields are absent', () => {
    const onOpen = vi.fn();

    render(
      <ResultCard
        offer={makeOffer({ id: 5, promoCode: null, sourceUrl: '', sourceName: null, distanceMetres: 500 })}
        locale="en"
        onOpen={onOpen}
      />,
    );

    expect(byCy('result-card')).toBeTruthy();
    expect(byCy('offer-code')).toBeNull();
    expect(byCy('offer-code-copy')).toBeNull();
    expect(byCy('offer-source-credit')).toBeNull();
    expect(byCy('offer-category')?.textContent).toBe(translate('mfgApp.OfferCategory.DINING'));
    expect(byCy('result-card-distance')).toBeTruthy();

    fireEvent.click(byCy('result-card') as HTMLElement);
    expect(onOpen).toHaveBeenCalledWith(5);
  });

  it('renders category path, offer-type badges, brand, match reason, distance and OSM attribution while keeping source credit', () => {
    TranslatorContext.registerTranslations('en', {
      mfgApp: {
        OfferTaxonomy: {
          food_drink: { label: 'Food & drink', coffee: 'Coffee' },
          coffee_promo: 'Coffee promo',
        },
      },
    });
    const onOpen = vi.fn();

    render(
      <ResultCard
        offer={makeOffer({
          categoryPaths: [['food_drink', 'food_drink.coffee']],
          offerTypes: ['coffee_promo'],
          brandKey: 'lulu',
          match: {
            method: 'BRANCH',
            reasonCode: 'BRANCH_MATCH',
            confidence: 0.92,
            restriction: 'BRANCH',
            anchor: { type: 'BRANCH', nameEn: 'LuLu', nameAr: '\u0644\u0648\u0644\u0648', source: 'OSM' },
            distanceMetres: 820,
          },
        })}
        locale="en"
        onOpen={onOpen}
      />,
    );

    const path = screen.getByTestId('category-path');
    expect(path.textContent).toContain('Food & drink');
    expect(path.textContent).toContain('Coffee');
    const badges = screen.getAllByTestId('offer-type-badge');
    expect(badges).toHaveLength(1);
    expect(badges[0].textContent).toBe('Coffee promo');
    expect(screen.getByTestId('offer-brand').textContent).toContain('lulu');
    expect(screen.getByTestId('match-reason-text').textContent).toBe('Nearby LuLu');
    expect(screen.getByTestId('match-distance').textContent).toBe('820 m away');

    const osm = screen.getByTestId('osm-attribution') as HTMLAnchorElement;
    expect(osm.getAttribute('href')).toBe('https://www.openstreetmap.org/copyright');
    expect(osm.textContent).toBe('\u00a9 OpenStreetMap contributors');

    const credit = byCy('offer-source-credit') as HTMLAnchorElement;
    expect(credit.tagName).toBe('A');
    expect(credit.getAttribute('href')).toBe('https://example.test/offer-1');
    expect(credit.textContent).toBe(translate('mfgBrowse.offer.sourceCredit', { source: 'example.test' }));
  });

  it('shows the lower-confidence label and no OSM attribution for a category-based guess from an internal anchor', () => {
    render(
      <ResultCard
        offer={makeOffer({
          match: {
            method: 'PRODUCT_CATEGORY',
            reasonCode: 'CATEGORY_MATCH',
            confidence: 0.5,
            restriction: 'NONE',
            anchor: { type: 'BRANCH', nameEn: 'Corner Store', source: 'INTERNAL' },
            distanceMetres: 1200,
          },
        })}
        locale="en"
        onOpen={vi.fn()}
      />,
    );

    expect(screen.getByTestId('match-reason-text').textContent).toBe('Product match at nearby store');
    expect(screen.getByTestId('match-lower-confidence').textContent).toBe('Possible match based on category');
    expect(screen.getByTestId('match-distance').textContent).toBe('1.2 km away');
    expect(screen.queryByTestId('osm-attribution')).toBeNull();
  });

  it('falls back to taxonomy codes and renders gracefully for legacy offers without the new fields', () => {
    render(
      <ResultCard
        offer={makeOffer({
          categoryPaths: [['unknown_root', 'unknown_root.leaf']],
          offerTypes: [],
          brandKey: null,
          match: null,
        })}
        locale="en"
        onOpen={vi.fn()}
      />,
    );

    expect(screen.getByTestId('category-path').textContent).toContain('unknown_root');
    expect(screen.getByTestId('category-path').textContent).toContain('unknown_root.leaf');
    expect(screen.queryByTestId('offer-type-badge')).toBeNull();
    expect(screen.queryByTestId('offer-brand')).toBeNull();
    expect(screen.queryByTestId('match-reason')).toBeNull();
    expect(screen.queryByTestId('osm-attribution')).toBeNull();
    cleanup();

    expect(() => render(<ResultCard offer={makeOffer()} locale="en" onOpen={vi.fn()} />)).not.toThrow();
    expect(screen.queryByTestId('category-path')).toBeNull();
    expect(screen.queryByTestId('offer-types')).toBeNull();
    expect(screen.queryByTestId('match-reason')).toBeNull();
  });
});
