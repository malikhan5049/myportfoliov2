import React from 'react';
import { existsSync, readFileSync } from 'fs';
import path from 'path';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer, { updateLocale } from 'app/shared/reducers/locale';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arPlan from '../../../../i18n/ar-ly/mfgPlan.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enPlan from '../../../../i18n/en/mfgPlan.json';
import type { OfferDetail as OfferDetailModel, SocialProof } from '../api/types';
import browseReducer, { setGeolocationCoords, setRadiusMetres } from '../store/browse-slice';
import OfferDetail from './OfferDetail';

const makeDetail = (overrides: Partial<OfferDetailModel> = {}): OfferDetailModel => ({
  id: 42,
  offerKey: 'offer-42',
  titleEn: 'Coffee deal',
  titleAr: 'عرض القهوة',
  summaryEn: 'Save 25% on coffee',
  summaryAr: 'وفر 25% على القهوة',
  category: 'DINING',
  channel: 'IN_STORE',
  condition: 'NEW',
  price: 25,
  originalPrice: 40,
  currency: 'SAR',
  flyerUrl: 'https://example.test/flyer.pdf',
  flyerPages: 3,
  sourceUrl: 'https://example.test/offer-42',
  lastVerifiedAt: new Date().toISOString(),
  deepLink: 'myapp://offers/42',
  merchantId: 1,
  merchantSlug: 'cafe',
  merchantNameEn: 'Cafe',
  merchantNameAr: 'مقهى',
  merchantWebsite: 'https://cafe.example.test',
  merchantPhone: '+966500000000',
  merchantAppUrl: 'https://app.example.test/cafe',
  branchId: 5,
  branchCity: 'RIYADH',
  branchAddressEn: '123 Main St',
  branchAddressAr: 'شارع الرئيسي',
  branchHours: '09:00-23:00',
  branchLatitude: 24.7136,
  branchLongitude: 46.6753,
  eligibility: [
    {
      id: 1,
      kind: 'CARD',
      cardProductNameEn: 'Platinum Card',
      cardIssuer: 'Al Rajhi Bank',
      cardNetwork: 'Visa',
      cardType: 'CREDIT',
      textEn: 'Valid with any Al Rajhi Visa credit card',
      textAr: 'صالح مع أي بطاقة ائتمانية من الراجحي فيزا',
    },
    {
      id: 2,
      kind: 'PROGRAMME',
      programmeName: 'Loyalty Club',
      textEn: 'Join Loyalty Club',
      textAr: 'انضم إلى نادي الولاء',
    },
    { id: 3, kind: 'NONE' },
  ],
  windows: [
    {
      id: 1,
      validFrom: '2026-01-01T00:00:00Z',
      validTo: '2026-12-31T00:00:00Z',
      daysOfWeek: 'MON,TUE',
      startTime: '09:00',
      endTime: '12:00',
      timezone: 'Asia/Riyadh',
    },
    { id: 2, validFrom: '2026-06-01T00:00:00Z', validTo: null },
  ],
  ...overrides,
});

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const renderDetail = (offerId: number, locale = 'en') => {
  const store = configureStore({ reducer: { browse: browseReducer, locale: localeReducer } });
  if (locale !== 'en') {
    store.dispatch(updateLocale(locale));
  }
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[`/browse/offers/${offerId}`]}>
        <Routes>
          <Route path="/browse">
            <Route path="offers/:id" element={<OfferDetail offerId={offerId} />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

const renderDetailForPlan = (isAuthenticated: boolean, offerId = 42) => {
  const store = configureStore({
    reducer: {
      browse: browseReducer,
      locale: localeReducer,
      authentication: (state: { isAuthenticated: boolean } = { isAuthenticated }) => state,
    },
  });
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[`/mfg/browse/offers/${offerId}`]}>
        <Routes>
          <Route path="/mfg">
            <Route path="browse">
              <Route path="offers/:id" element={<OfferDetail offerId={offerId} />} />
            </Route>
            <Route path="plan" element={<div data-cy="plan-page-stub">Plan page</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.registerTranslations('en', enPlan);
  TranslatorContext.registerTranslations('ar-ly', arPlan);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('OfferDetail', () => {
  it('renders_all_detail_fields_for_a_branch_offer', async () => {
    const detail = makeDetail();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/42');
    expect(byCy('offer-detail')).toBeTruthy();
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
    expect(screen.getByText('Save 25% on coffee')).toBeTruthy();

    // branch + address + hours
    expect(byCy('branch-info').textContent).toContain('123 Main St');
    expect(byCy('branch-info').textContent).toContain('09:00-23:00');
    expect(byCy('branch-info').textContent).toContain(translate('mfgBrowse.city.riyadh'));

    // OSM map link
    const mapLink = byCy('offer-map-link') as HTMLAnchorElement;
    expect(mapLink.getAttribute('href')).toBe('https://www.openstreetmap.org/?mlat=24.7136&mlon=46.6753#map=16/24.7136/46.6753');
    expect(mapLink.getAttribute('target')).toBe('_blank');
    expect(mapLink.getAttribute('rel')).toContain('noopener');

    // website + phone + app + deep link
    const website = byCy('offer-website-link') as HTMLAnchorElement;
    expect(website.getAttribute('href')).toBe('https://cafe.example.test');
    expect(website.getAttribute('target')).toBe('_blank');
    expect(website.getAttribute('rel')).toContain('noopener');

    const phone = byCy('offer-phone-link') as HTMLAnchorElement;
    expect(phone.getAttribute('href')).toBe('tel:+966500000000');

    const appLink = byCy('offer-app-link') as HTMLAnchorElement;
    expect(appLink.getAttribute('href')).toBe('https://app.example.test/cafe');
    expect(appLink.getAttribute('target')).toBe('_blank');
    expect(appLink.getAttribute('rel')).toContain('noopener');

    const deepLink = byCy('offer-deep-link') as HTMLAnchorElement;
    expect(deepLink.getAttribute('href')).toBe('myapp://offers/42');

    // eligibility rule text and D22 scope fields spelled out
    const rootText = byCy('offer-detail').textContent ?? '';
    expect(rootText).toContain('Valid with any Al Rajhi Visa credit card');
    expect(rootText).toContain(translate('mfgBrowse.detail.eligibilityFields.issuer', { issuer: 'Al Rajhi Bank' }));
    expect(rootText).toContain(translate('mfgBrowse.detail.eligibilityFields.network', { network: 'Visa' }));
    expect(rootText).toContain(translate('mfgBrowse.detail.eligibilityFields.cardType', { cardType: 'CREDIT' }));
    expect(rootText).toContain(translate('mfgBrowse.detail.eligibilityFields.cardProduct', { cardProduct: 'Platinum Card' }));
    expect(rootText).toContain(translate('mfgBrowse.detail.eligibilityFields.programme', { programme: 'Loyalty Club' }));
    expect(rootText).toContain('Join Loyalty Club');
    expect(rootText).toContain(translate('mfgBrowse.offer.unlock.none'));

    // windows incl. unbounded
    const windowsText = byCy('offer-windows').textContent ?? '';
    expect(windowsText).toContain(translate('mfgBrowse.offer.validFrom', { date: '2026-01-01' }));
    expect(windowsText).toContain(translate('mfgBrowse.offer.validTo', { date: '2026-12-31' }));
    expect(windowsText).toContain(translate('mfgBrowse.detail.windowDays', { days: 'MON,TUE' }));
    expect(windowsText).toContain(translate('mfgBrowse.detail.windowTime', { start: '09:00', end: '12:00' }));
    expect(windowsText).toContain(translate('mfgBrowse.offer.unbounded'));

    // verified
    expect(byCy('offer-verified').textContent).toBe(translate('mfgBrowse.detail.verifiedToday'));

    // source + flyer + pages
    const source = byCy('offer-source-link') as HTMLAnchorElement;
    expect(source.getAttribute('href')).toBe('https://example.test/offer-42');
    expect(source.getAttribute('target')).toBe('_blank');
    expect(source.getAttribute('rel')).toContain('noopener');

    const flyer = byCy('offer-flyer-link') as HTMLAnchorElement;
    expect(flyer.getAttribute('href')).toBe('https://example.test/flyer.pdf');
    expect(flyer.getAttribute('target')).toBe('_blank');
    expect(flyer.getAttribute('rel')).toContain('noopener');
    expect(byCy('offer-flyer-pages').textContent).toBe(translate('mfgBrowse.detail.pagesCount', { pages: 3 }));

    // condition + price
    expect(rootText).toContain(translate('mfgBrowse.offer.condition.NEW'));
    const priceValue = translate('mfgBrowse.offer.priceValue', { amount: 25, currency: 'SAR' });
    expect(rootText).toContain(translate('mfgBrowse.offer.price', { price: priceValue }));

    // back link
    expect(byCy('offer-back-link').getAttribute('href')).toBe('/browse');
  });

  it('shows_not_found_state_on_404', async () => {
    vi.spyOn(axios, 'get').mockRejectedValue(
      Object.assign(new Error('Request failed with status code 404'), { response: { status: 404 } }),
    );

    renderDetail(404);

    await waitFor(() => expect(byCy('offer-not-found')).toBeTruthy());
    expect(byCy('offer-not-found').textContent).toContain(translate('mfgBrowse.detail.notFound'));
    expect(byCy('offer-detail')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-error"]')).toBeNull();
  });

  it('uses_http_status_for_not_found_even_when_message_has_no_404_text', async () => {
    vi.spyOn(axios, 'get').mockRejectedValue(Object.assign(new Error('gone'), { response: { status: 404 } }));

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-not-found')).toBeTruthy());
    expect(document.querySelector('[data-cy="offer-error"]')).toBeNull();
  });

  it('does_not_classify_an_error_as_not_found_from_message_text_alone', async () => {
    vi.spyOn(axios, 'get').mockRejectedValue(new Error('upstream error 404 in body'));

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-error')).toBeTruthy());
    expect(document.querySelector('[data-cy="offer-not-found"]')).toBeNull();
  });

  it('renders_not_found_for_an_invalid_offer_id_without_requesting', () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail() } as never);

    renderDetail(Number.NaN);

    expect(byCy('offer-not-found').textContent).toContain(translate('mfgBrowse.detail.notFound'));
    expect(document.querySelector('[data-cy="offer-loading"]')).toBeNull();
    expect(getSpy).not.toHaveBeenCalled();
  });

  it('shows_loading_state_with_aria_live', () => {
    vi.spyOn(axios, 'get').mockImplementation(() => new Promise(() => undefined) as never);

    renderDetail(42);

    const loading = byCy('offer-loading');
    expect(loading.textContent).toContain(translate('mfgBrowse.detail.loading'));
    expect(loading.getAttribute('aria-live')).toBe('polite');
  });

  it('shows_error_state_when_request_fails', async () => {
    vi.spyOn(axios, 'get').mockRejectedValue(new Error('network down'));

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-error')).toBeTruthy());
    const error = byCy('offer-error');
    expect(error.textContent).toContain(translate('mfgBrowse.detail.loadError'));
    expect(error.getAttribute('role')).toBe('alert');
  });

  it('renders_online_offer_without_branch_cleanly', async () => {
    const detail = makeDetail({
      channel: 'ONLINE',
      branchId: null,
      branchCity: null,
      branchAddressEn: null,
      branchAddressAr: null,
      branchHours: null,
      branchLatitude: null,
      branchLongitude: null,
    });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(document.querySelector('[data-cy="branch-info"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-map-link"]')).toBeNull();
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
  });

  it('ar_ly_missing_arabic_title_shows_english_title_with_d17_badge_and_never_empty', async () => {
    const detail = makeDetail({ titleEn: 'Coffee deal', titleAr: null, summaryAr: 'وفر 25% على القهوة', merchantNameAr: 'مقهى' });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42, 'ar-ly');

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    const title = byCy('offer-title');
    expect(title.textContent).toBe('Coffee deal');
    expect((title.textContent ?? '').trim().length).toBeGreaterThan(0);

    const badges = document.querySelectorAll('[data-cy="english-only-badge"]');
    expect(badges.length).toBeGreaterThan(0);
    expect(badges[0].textContent).toContain(translate('mfgBrowse.englishOnly'));
  });

  it('ar_ly_whitespace_arabic_title_falls_back_to_english_with_badge', async () => {
    const detail = makeDetail({ titleEn: 'Coffee deal', titleAr: '   ', summaryAr: 'وفر 25% على القهوة', merchantNameAr: 'مقهى' });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42, 'ar-ly');

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
    expect(document.querySelectorAll('[data-cy="english-only-badge"]').length).toBeGreaterThan(0);
  });

  it('ar_ly_arabic_title_shows_arabic_without_badge', async () => {
    const detail = makeDetail();
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42, 'ar-ly');

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(byCy('offer-title').textContent).toBe('عرض القهوة');
    expect(document.querySelector('[data-cy="english-only-badge"]')).toBeNull();
  });

  it('renders_pipe_list_scope_fields_as_translated_or_alternatives_without_raw_pipes', async () => {
    const detail = makeDetail({
      eligibility: [
        {
          id: 1,
          kind: 'CARD',
          cardIssuer: 'Al Rajhi Bank|SNB',
          cardNetwork: 'Mastercard|Visa',
          cardType: 'CREDIT|DEBIT',
          cardProductNameEn: 'Platinum|Gold',
          textEn: 'Eligible card required',
          textAr: 'بطاقة مؤهلة مطلوبة',
        },
      ],
    });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42);
    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());

    const eligibilityText = byCy('offer-eligibility').textContent ?? '';
    const or = translate('mfgBrowse.detail.eligibilityOr');
    expect(or.trim().length).toBeGreaterThan(0);
    expect(eligibilityText).toContain(`Mastercard${or}Visa`);
    expect(eligibilityText).toContain(`Al Rajhi Bank${or}SNB`);
    expect(eligibilityText).toContain(`CREDIT${or}DEBIT`);
    expect(eligibilityText).toContain(`Platinum${or}Gold`);
    expect(eligibilityText).not.toContain('|');
    expect(byCy('offer-detail').textContent ?? '').not.toContain('|');
  });

  it('renders_visible_social_proof_count_and_demo_badge', async () => {
    const detail = makeDetail();
    const socialProof: SocialProof = { offerId: 42, distinctSavers: 50, threshold: 10, visible: true, demoData: true };
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === '/services/mfg/api/public/offers/42/social-proof') {
        return { data: socialProof } as never;
      }
      if (url === '/services/mfg/api/public/offers/42') {
        return { data: detail } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-social-proof')).toBeTruthy());
    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/42/social-proof');
    expect(byCy('offer-social-proof').textContent).toContain(translate('mfgBrowse.detail.socialProof', { count: 50 }));
    expect(byCy('offer-demo-badge').textContent).toContain(translate('mfgBrowse.detail.demoBadge'));
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
  });

  it('renders_neither_social_proof_nor_demo_badge_when_not_visible', async () => {
    const detail = makeDetail();
    const socialProof: SocialProof = { offerId: 42, distinctSavers: null, threshold: 10, visible: false, demoData: false };
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === '/services/mfg/api/public/offers/42/social-proof') {
        return { data: socialProof } as never;
      }
      return { data: detail } as never;
    });

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(document.querySelector('[data-cy="offer-social-proof"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-demo-badge"]')).toBeNull();
  });

  it('still_renders_offer_detail_when_social_proof_request_fails', async () => {
    const detail = makeDetail();
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === '/services/mfg/api/public/offers/42/social-proof') {
        throw new Error('social proof unavailable');
      }
      return { data: detail } as never;
    });

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
    expect(document.querySelector('[data-cy="offer-error"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-social-proof"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-demo-badge"]')).toBeNull();
  });

  it('never_claims_full_bilingual_support', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail() } as never);

    const { container } = renderDetail(42);
    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());

    expect(container.textContent ?? '').not.toMatch(/bilingual/i);
    expect(JSON.stringify(enBrowse)).not.toMatch(/bilingual/i);
    expect(JSON.stringify(arBrowse)).not.toMatch(/bilingual/i);
  });

  it('all_visible_chrome_comes_from_i18n_in_ar_ly', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail() } as never);

    renderDetail(42, 'ar-ly');
    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());

    const text = byCy('offer-detail').textContent ?? '';
    expect(text).toContain(translate('mfgBrowse.detail.address'));
    expect(text).toContain(translate('mfgBrowse.detail.hours'));
    expect(text).toContain(translate('mfgBrowse.detail.map'));
    expect(text).toContain(translate('mfgBrowse.detail.website'));
    expect(text).toContain(translate('mfgBrowse.detail.phone'));
    expect(text).toContain(translate('mfgBrowse.detail.app'));
    expect(text).toContain(translate('mfgBrowse.detail.deepLink'));
    expect(text).toContain(translate('mfgBrowse.detail.eligibility'));
    expect(text).toContain(translate('mfgBrowse.detail.windows'));
    expect(text).toContain(translate('mfgBrowse.detail.source'));
    expect(text).toContain(translate('mfgBrowse.detail.flyer'));
    expect(text).toContain(translate('mfgBrowse.detail.back'));

    expect(text).not.toContain('Address');
    expect(text).not.toContain('Website');
    expect(text).not.toContain('Phone');
    expect(text).not.toContain('Eligibility');
    expect(text).not.toContain('Validity windows');
    expect(text).not.toContain('Source');
    expect(text).not.toContain('Flyer');
  });

  it('localises_registry_city_names_in_the_branch_section', async () => {
    const detail = makeDetail({ branchCity: 'Al Ahsa' });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42, 'ar-ly');

    await waitFor(() => expect(byCy('branch-info')).toBeTruthy());
    expect(byCy('branch-info').textContent).toContain(translate('mfgBrowse.city.al_ahsa'));
    expect(byCy('branch-info').textContent).not.toContain('Al Ahsa');
  });

  it('renders_promo_code_and_copies_it_to_the_clipboard', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail({ promoCode: ' SAVE25 ' }) } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('detail-promo-code')).toBeTruthy());
    expect(byCy('detail-promo-code').textContent).toContain(translate('mfgBrowse.detail.promoCode'));
    expect(byCy('detail-promo-code').textContent).toContain('SAVE25');
    expect(document.querySelector('[data-cy="detail-promo-code-copied"]')).toBeNull();

    fireEvent.click(byCy('detail-promo-code-copy'));

    await waitFor(() => expect(byCy('detail-promo-code-copied')).toBeTruthy());
    expect(writeText).toHaveBeenCalledWith('SAVE25');
    expect(byCy('detail-promo-code-copied').textContent).toBe(translate('mfgBrowse.detail.copied'));
  });

  it('keeps_promo_code_without_copied_indicator_when_clipboard_write_fails', async () => {
    const writeText = vi.fn().mockRejectedValue(new Error('denied'));
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail({ promoCode: 'SAVE25' }) } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('detail-promo-code')).toBeTruthy());
    fireEvent.click(byCy('detail-promo-code-copy'));

    await waitFor(() => expect(writeText).toHaveBeenCalledWith('SAVE25'));
    expect(byCy('detail-promo-code').textContent).toContain('SAVE25');
    expect(document.querySelector('[data-cy="detail-promo-code-copied"]')).toBeNull();
  });

  it('renders_benefit_summary_for_percent', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail({ benefitType: 'PERCENT', benefitValue: 25 }) } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('detail-benefit')).toBeTruthy());
    expect(byCy('detail-benefit').textContent).toBe(
      translate('mfgBrowse.detail.benefit', { benefit: `${translate('mfgBrowse.benefit.PERCENT')} 25%` }),
    );
  });

  it('renders_benefit_summary_for_fixed_amount', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail({ benefitType: 'FIXED_AMOUNT', benefitValue: 50 }) } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('detail-benefit')).toBeTruthy());
    expect(byCy('detail-benefit').textContent).toBe(
      translate('mfgBrowse.detail.benefit', {
        benefit: `${translate('mfgBrowse.benefit.FIXED_AMOUNT')} ${translate('mfgBrowse.offer.priceValue', { amount: 50, currency: 'SAR' })}`,
      }),
    );
  });

  it('renders_source_name_license_attribution_and_region_context', async () => {
    const detail = makeDetail({
      sourceName: 'Official Flyer',
      sourceLicense: 'CC BY 4.0',
      sourceAttributionUrl: 'https://example.test/attribution',
      countryCode: 'SA',
      cityKey: 'riyadh',
      marketScope: 'CITY',
    });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('detail-source-name')).toBeTruthy());
    expect(byCy('detail-source-name').textContent).toBe(translate('mfgBrowse.detail.sourceName', { name: 'Official Flyer' }));
    expect(byCy('detail-source-license').textContent).toBe(translate('mfgBrowse.detail.license', { license: 'CC BY 4.0' }));
    const attribution = byCy('detail-source-attribution') as HTMLAnchorElement;
    expect(attribution.getAttribute('href')).toBe('https://example.test/attribution');
    expect(attribution.getAttribute('target')).toBe('_blank');
    expect(attribution.getAttribute('rel')).toContain('noopener');
    expect(attribution.textContent).toBe(translate('mfgBrowse.detail.attribution'));

    const separator = translate('mfgBrowse.detail.separator');
    expect(byCy('detail-region').textContent).toBe(
      translate('mfgBrowse.detail.region', { region: ['SA', 'riyadh', 'CITY'].join(separator) }),
    );

    // existing source link and verified age are preserved
    expect(byCy('offer-source-link').getAttribute('href')).toBe('https://example.test/offer-42');
    expect(byCy('offer-verified').textContent).toBe(translate('mfgBrowse.detail.verifiedToday'));
  });

  it('does_not_render_optional_sections_when_fields_are_absent', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail() } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    for (const cy of [
      'detail-promo-code',
      'detail-benefit',
      'detail-source-name',
      'detail-source-license',
      'detail-source-attribution',
      'detail-region',
    ]) {
      expect(document.querySelector(`[data-cy="${cy}"]`)).toBeNull();
    }
  });

  it('contains_no_hardcoded_english_chrome_literals_in_source', () => {
    const candidateBases = [
      'src/main/webapp/app/modules/browse/components',
      'app/modules/browse/components',
      'mfg/src/main/webapp/app/modules/browse/components',
    ];
    const readComponentSource = (name: string): string => {
      for (const base of candidateBases) {
        const candidate = path.resolve(process.cwd(), base, name);
        if (existsSync(candidate)) {
          return readFileSync(candidate, 'utf8');
        }
      }
      throw new Error(`Could not locate ${name} from ${process.cwd()}`);
    };
    const detailSource = readComponentSource('OfferDetail.tsx');
    const ruleSource = readComponentSource('EligibilityRuleLine.tsx');
    const forbidden =
      /['"](Address|Website|Phone|Eligibility|Validity windows|Offer not found|Could not load this offer|Back|Source|Flyer|Loading)/;
    expect(detailSource).not.toMatch(forbidden);
    expect(ruleSource).not.toMatch(forbidden);
  });

  it('anonymous plan action creates identity then commitment and navigates to the plan page', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail() } as never);
    const postSpy = vi.spyOn(axios, 'post').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === '/services/mfg/api/identity/anonymous') {
        return { data: { userKey: 'anon-key-1' } } as never;
      }
      if (url === '/services/mfg/api/me/commitments') {
        return {
          data: {
            id: 1,
            kind: 'PLAN',
            status: 'DRAFT',
            city: null,
            budgetAmount: null,
            startsAt: null,
            deadline: null,
            items: [],
          },
        } as never;
      }
      throw new Error(`unexpected POST ${url}`);
    });

    renderDetailForPlan(false);

    await waitFor(() => expect(byCy('offer-plan-button')).toBeTruthy());
    expect(byCy('offer-plan-button').textContent).toBe(translate('mfgPlan.offer.planButton'));
    fireEvent.click(byCy('offer-plan-button'));

    await waitFor(() => expect(byCy('plan-page-stub')).toBeTruthy());
    expect(postSpy.mock.calls.map(call => call[0])).toEqual(['/services/mfg/api/identity/anonymous', '/services/mfg/api/me/commitments']);
    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitments', {
      kind: 'PLAN',
      offerId: 42,
      plannedAmount: 25,
    });
    expect(localStorage.getItem('mfg.identity.anonId')).toBe('anon-key-1');
  });

  it('authenticated plan action skips anonymous identity and creates the commitment', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail() } as never);
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({
      data: { id: 1, kind: 'PLAN', status: 'DRAFT', city: null, budgetAmount: null, startsAt: null, deadline: null, items: [] },
    } as never);

    renderDetailForPlan(true);

    await waitFor(() => expect(byCy('offer-plan-button')).toBeTruthy());
    fireEvent.click(byCy('offer-plan-button'));

    await waitFor(() => expect(byCy('plan-page-stub')).toBeTruthy());
    expect(postSpy.mock.calls.map(call => call[0])).toEqual(['/services/mfg/api/me/commitments']);
    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitments', {
      kind: 'PLAN',
      offerId: 42,
      plannedAmount: 25,
    });
  });

  it('plan action failure shows the translated plan error and keeps the offer detail visible', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail() } as never);
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('network down'));

    renderDetailForPlan(false);

    await waitFor(() => expect(byCy('offer-plan-button')).toBeTruthy());
    fireEvent.click(byCy('offer-plan-button'));

    await waitFor(() => expect(byCy('plan-error')).toBeTruthy());
    expect(byCy('plan-error').textContent).toContain(translate('mfgPlan.offer.planError'));
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
    expect(byCy('offer-plan-button').hasAttribute('disabled')).toBe(false);
    expect(document.querySelector('[data-cy="plan-page-stub"]')).toBeNull();
  });

  it('shows affiliate disclosure and routes merchant links through the outbound redirect for affiliate offers', async () => {
    const detail = makeDetail({
      affiliateDisclosure: true,
      affiliateProgram: 'Partner Network',
      sourceName: 'Official Flyer',
      sourceAttributionUrl: 'https://example.test/attribution',
    });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: detail } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());

    expect(byCy('offer-affiliate-disclosure').textContent).toBe(translate('mfgBrowse.detail.affiliateDisclosure'));
    const cta = byCy('offer-affiliate-link') as HTMLAnchorElement;
    expect(cta.tagName).toBe('A');
    expect(cta.getAttribute('href')).toBe('/services/mfg/api/public/offers/42/out');
    expect(cta.getAttribute('target')).toBe('_blank');
    expect(cta.getAttribute('rel')).toBe('noopener noreferrer');
    expect(cta.textContent).toBe(translate('mfgBrowse.offer.viewAtMerchant'));

    const website = byCy('offer-website-link') as HTMLAnchorElement;
    expect(website.getAttribute('href')).toBe('/services/mfg/api/public/offers/42/out');
    const deepLink = byCy('offer-deep-link') as HTMLAnchorElement;
    expect(deepLink.getAttribute('href')).toBe('/services/mfg/api/public/offers/42/out');

    // Non-merchant links keep their raw destinations.
    expect((byCy('offer-source-link') as HTMLAnchorElement).getAttribute('href')).toBe('https://example.test/offer-42');
    expect((byCy('detail-source-attribution') as HTMLAnchorElement).getAttribute('href')).toBe('https://example.test/attribution');
    expect((byCy('offer-flyer-link') as HTMLAnchorElement).getAttribute('href')).toBe('https://example.test/flyer.pdf');
    expect((byCy('offer-app-link') as HTMLAnchorElement).getAttribute('href')).toBe('https://app.example.test/cafe');
    expect((byCy('offer-map-link') as HTMLAnchorElement).getAttribute('href')).toBe(
      'https://www.openstreetmap.org/?mlat=24.7136&mlon=46.6753#map=16/24.7136/46.6753',
    );
  });

  it('treats an offer with only an affiliateProgram as affiliate', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail({ affiliateProgram: 'Partner Feed' }) } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(byCy('offer-affiliate-disclosure')).toBeTruthy();
    expect((byCy('offer-affiliate-link') as HTMLAnchorElement).getAttribute('href')).toBe('/services/mfg/api/public/offers/42/out');
    expect((byCy('offer-website-link') as HTMLAnchorElement).getAttribute('href')).toBe('/services/mfg/api/public/offers/42/out');
    expect((byCy('offer-deep-link') as HTMLAnchorElement).getAttribute('href')).toBe('/services/mfg/api/public/offers/42/out');
  });

  it('renders raw merchant links and no affiliate UI for non-affiliate offers', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeDetail({ affiliateDisclosure: false, affiliateProgram: null }) } as never);

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(document.querySelector('[data-cy="offer-affiliate-disclosure"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-affiliate-link"]')).toBeNull();
    expect((byCy('offer-website-link') as HTMLAnchorElement).getAttribute('href')).toBe('https://cafe.example.test');
    expect((byCy('offer-deep-link') as HTMLAnchorElement).getAttribute('href')).toBe('myapp://offers/42');
  });

  it('renders taxonomy breadcrumb, offer types, brand, match reason, distance and OSM attribution', async () => {
    TranslatorContext.registerTranslations('en', {
      mfgApp: {
        OfferTaxonomy: {
          food_drink: { label: 'Food & drink', coffee: 'Coffee' },
          coffee_promo: 'Coffee promo',
        },
      },
    });
    const detail = makeDetail({
      sourceName: 'Official Flyer',
      categoryPaths: [['food_drink', 'food_drink.coffee']],
      offerTypes: ['coffee_promo'],
      brandKey: 'lulu',
      match: {
        method: 'BRANCH',
        reasonCode: 'BRANCH_MATCH',
        confidence: 0.92,
        restriction: 'BRANCH',
        anchor: { type: 'BRANCH', nameEn: 'LuLu', source: 'OSM' },
        distanceMetres: 820,
      },
    });
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url.endsWith('/timing') || url.endsWith('/social-proof')) {
        return { data: null } as never;
      }
      return { data: detail } as never;
    });

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    const categoryPathEl = screen.getByTestId('category-path');
    expect(categoryPathEl.textContent).toContain('Food & drink');
    expect(categoryPathEl.textContent).toContain('Coffee');
    const badges = screen.getAllByTestId('offer-type-badge');
    expect(badges).toHaveLength(1);
    expect(badges[0].textContent).toBe('Coffee promo');
    expect(screen.getByTestId('offer-brand').textContent).toContain('lulu');
    expect(screen.getByTestId('match-reason-text').textContent).toBe('Nearby LuLu');
    expect(screen.getByTestId('match-distance').textContent).toBe('820 m away');

    const osm = screen.getByTestId('osm-attribution') as HTMLAnchorElement;
    expect(osm.getAttribute('href')).toBe('https://www.openstreetmap.org/copyright');
    expect(osm.getAttribute('target')).toBe('_blank');
    expect(osm.getAttribute('rel')).toBe('noopener noreferrer');
    expect(osm.textContent).toBe('\u00a9 OpenStreetMap contributors');

    expect(byCy('offer-source-link').getAttribute('href')).toBe('https://example.test/offer-42');
    expect(byCy('detail-source-name').textContent).toBe(translate('mfgBrowse.detail.sourceName', { name: 'Official Flyer' }));
  });

  it('renders no match reason or OSM attribution when the detail has no match', async () => {
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url.endsWith('/timing') || url.endsWith('/social-proof')) {
        return { data: null } as never;
      }
      return { data: makeDetail({ match: null, categoryPaths: undefined, offerTypes: undefined, brandKey: null }) } as never;
    });

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(screen.queryByTestId('match-reason')).toBeNull();
    expect(screen.queryByTestId('match-lower-confidence')).toBeNull();
    expect(screen.queryByTestId('osm-attribution')).toBeNull();
    expect(screen.queryByTestId('category-path')).toBeNull();
    expect(screen.queryByTestId('offer-type-badge')).toBeNull();
    expect(screen.queryByTestId('offer-brand')).toBeNull();
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
  });

  it('requests the offer detail with the active browse coordinates and radius when present', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url.endsWith('/timing') || url.endsWith('/social-proof')) {
        return { data: null } as never;
      }
      return { data: makeDetail() } as never;
    });
    const store = configureStore({ reducer: { browse: browseReducer, locale: localeReducer } });
    store.dispatch(setGeolocationCoords({ lat: 24.7136, lon: 46.6753 }));
    store.dispatch(setRadiusMetres(5000));

    render(
      <Provider store={store}>
        <MemoryRouter initialEntries={['/browse/offers/42']}>
          <Routes>
            <Route path="/browse">
              <Route path="offers/:id" element={<OfferDetail offerId={42} />} />
            </Route>
          </Routes>
        </MemoryRouter>
      </Provider>,
    );

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    const call = getSpy.mock.calls.find(entry => entry[0] === '/services/mfg/api/public/offers/42');
    expect(call).toBeTruthy();
    expect(call?.[1]).toEqual({ params: { lat: 24.7136, lon: 46.6753, radius: 5000 } });
  });

  it('requests the offer detail without location context when no browse coordinates are active', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url.endsWith('/timing') || url.endsWith('/social-proof')) {
        return { data: null } as never;
      }
      return { data: makeDetail() } as never;
    });

    renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    const call = getSpy.mock.calls.find(entry => entry[0] === '/services/mfg/api/public/offers/42');
    expect(call).toBeTruthy();
    expect(call?.[1]).toBeUndefined();
  });
});
