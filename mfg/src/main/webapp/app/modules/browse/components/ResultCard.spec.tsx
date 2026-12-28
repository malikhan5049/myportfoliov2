import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, fireEvent, render } from '@testing-library/react';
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
});
