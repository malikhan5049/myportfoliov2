import { describe, expect, it, vi } from 'vitest';

import arPlan from '../../../i18n/ar-ly/mfgPlan.json';
import enPlan from '../../../i18n/en/mfgPlan.json';
import { formatAmount } from './plan-format';
import {
  buildShareCardModel,
  buildShareCardSvg,
  shareCardFileName,
  shareSavingsCard,
  type ShareCardCopy,
  type ShareCardModel,
} from './share-card';

const enCopy: ShareCardCopy = {
  headline: 'I saved {{amount}} with MFG',
  subline: 'Tracked in my MFG savings ledger',
  brand: 'MFG',
};

const arCopy: ShareCardCopy = {
  headline: 'وفّرت {{amount}} مع MFG',
  subline: 'مُسجّلة في سجل مدخراتي مع MFG',
  brand: 'MFG',
};

const makeModel = (overrides: Partial<ShareCardModel> = {}): ShareCardModel => ({
  ...buildShareCardModel({ totalSaved: 245.5, locale: 'en', copy: enCopy }),
  ...overrides,
});

describe('buildShareCardModel', () => {
  it('formats the amount and interpolates the headline for English', () => {
    const model = buildShareCardModel({ totalSaved: 245.5, locale: 'en', copy: enCopy });
    const amount = formatAmount(245.5, 'en');

    expect(model).toEqual({
      locale: 'en',
      dir: 'ltr',
      brand: 'MFG',
      headline: `I saved ${amount} with MFG`,
      subline: 'Tracked in my MFG savings ledger',
      amount,
      width: 1080,
      height: 1080,
    });
  });

  it('formats the amount in SAR and sets RTL for ar-ly', () => {
    const model = buildShareCardModel({ totalSaved: 245.5, locale: 'ar-ly', copy: arCopy });

    expect(model.amount).toBe(formatAmount(245.5, 'ar-ly'));
    expect(model.amount).toContain('ر.س');
    expect(model.amount).not.toBe(formatAmount(245.5, 'en'));
    expect(model.dir).toBe('rtl');
    expect(model.locale).toBe('ar-ly');
    expect(model.headline).toBe(`وفّرت ${model.amount} مع MFG`);
    expect(model.headline).toContain(model.amount);
    expect(model.width).toBe(1080);
    expect(model.height).toBe(1080);
  });

  it('leaves a headline without a placeholder unchanged', () => {
    const model = buildShareCardModel({
      totalSaved: 10,
      locale: 'en',
      copy: { ...enCopy, headline: 'My savings with MFG' },
    });

    expect(model.headline).toBe('My savings with MFG');
    expect(model.amount).toBe(formatAmount(10, 'en'));
  });

  it('falls back to a formatted zero for non-finite totals', () => {
    for (const totalSaved of [Number.NaN, Number.POSITIVE_INFINITY, Number.NEGATIVE_INFINITY]) {
      const model = buildShareCardModel({ totalSaved, locale: 'en', copy: enCopy });
      expect(model.amount).toBe(formatAmount(0, 'en'));
      expect(model.headline).toBe(`I saved ${formatAmount(0, 'en')} with MFG`);
    }
  });
});

describe('buildShareCardSvg', () => {
  it('renders a standalone 1080x1080 SVG with amount, brand and LTR text anchoring', () => {
    const model = makeModel();
    const svg = buildShareCardSvg(model);

    expect(svg.startsWith('<svg')).toBe(true);
    expect(svg).toContain('width="1080"');
    expect(svg).toContain('height="1080"');
    expect(svg).toContain('viewBox="0 0 1080 1080"');
    expect(svg).toContain('direction="ltr"');
    expect(svg).not.toContain('direction="rtl"');
    expect(svg).toContain('text-anchor="middle"');
    expect(svg).toContain('linearGradient');
    expect(svg).toContain('circle');
    expect(svg).toContain(model.amount);
    expect(svg).toContain('MFG');
    expect(svg).toContain('I saved');
    expect(svg).toContain('Tracked in my MFG savings ledger');
    expect(svg).toContain('tabular-nums');
    expect(svg).toContain('Noto Sans Arabic');
  });

  it('sets RTL direction and keeps Arabic copy for ar-ly', () => {
    const model = buildShareCardModel({ totalSaved: 245.5, locale: 'ar-ly', copy: arCopy });
    const svg = buildShareCardSvg(model);

    expect(svg.startsWith('<svg')).toBe(true);
    expect(svg).toContain('direction="rtl"');
    expect(svg).not.toContain('direction="ltr"');
    expect(svg).toContain('text-anchor="middle"');
    expect(svg).toContain(model.amount);
    expect(svg).toContain('وفّرت');
    expect(svg).toContain('مُسجّلة في سجل مدخراتي مع MFG');
  });

  it('XML-escapes every interpolated string', () => {
    const riskyCopy: ShareCardCopy = {
      headline: `<script>&"' {{amount}}`,
      subline: `<subline>&"'`,
      brand: `<brand>&"'`,
    };
    const model = buildShareCardModel({ totalSaved: 10, locale: 'en', copy: riskyCopy });
    const svg = buildShareCardSvg(model);

    expect(svg).not.toContain('<script>');
    expect(svg).not.toContain('<subline>');
    expect(svg).not.toContain('<brand>');
    expect(svg).toContain('&lt;script&gt;&amp;&quot;&#39;');
    expect(svg).toContain('&lt;subline&gt;&amp;&quot;&#39;');
    expect(svg).toContain('&lt;brand&gt;&amp;&quot;&#39;');
  });
});

describe('shareCardFileName', () => {
  it('includes the locale in the PNG file name', () => {
    expect(shareCardFileName('en')).toBe('mfg-savings-en.png');
    expect(shareCardFileName('ar-ly')).toBe('mfg-savings-ar-ly.png');
  });
});

describe('shareSavingsCard', () => {
  const blob = () => new Blob(['png-bytes'], { type: 'image/png' });

  it('uses Web Share when available and returns shared', async () => {
    const model = makeModel();
    const png = blob();
    const share = vi.fn().mockResolvedValue(undefined);
    const canShare = vi.fn().mockReturnValue(true);
    const download = vi.fn();

    const outcome = await shareSavingsCard(model, { renderBlob: () => Promise.resolve(png), share, canShare, download });

    expect(outcome).toBe('shared');
    expect(download).not.toHaveBeenCalled();
    expect(canShare).toHaveBeenCalledTimes(1);
    const shared = share.mock.calls[0][0];
    expect(shared.title).toBe(model.headline);
    expect(shared.files).toHaveLength(1);
    expect(shared.files[0].name).toBe('mfg-savings-en.png');
    expect(shared.files[0].type).toBe('image/png');
    expect(canShare.mock.calls[0][0]).toBe(shared);
  });

  it('returns cancelled when the share sheet is aborted', async () => {
    const model = makeModel();
    const abortError = Object.assign(new Error('cancelled'), { name: 'AbortError' });
    const share = vi.fn().mockRejectedValue(abortError);
    const download = vi.fn();

    const outcome = await shareSavingsCard(model, {
      renderBlob: () => Promise.resolve(blob()),
      canShare: () => true,
      share,
      download,
    });

    expect(outcome).toBe('cancelled');
    expect(download).not.toHaveBeenCalled();
  });

  it('downloads the blob when Web Share is unavailable', async () => {
    const model = makeModel();
    const png = blob();
    const download = vi.fn();
    const share = vi.fn();

    const outcome = await shareSavingsCard(model, { renderBlob: () => Promise.resolve(png), download, share });

    expect(outcome).toBe('downloaded');
    expect(download).toHaveBeenCalledWith(png, 'mfg-savings-en.png');
    expect(share).not.toHaveBeenCalled();
  });

  it('downloads the blob when canShare rejects files', async () => {
    const model = makeModel();
    const png = blob();
    const download = vi.fn();
    const share = vi.fn();

    const outcome = await shareSavingsCard(model, {
      renderBlob: () => Promise.resolve(png),
      canShare: () => false,
      share,
      download,
    });

    expect(outcome).toBe('downloaded');
    expect(download).toHaveBeenCalledWith(png, 'mfg-savings-en.png');
    expect(share).not.toHaveBeenCalled();
  });

  it('falls back to download when share fails for a non-abort reason', async () => {
    const model = makeModel();
    const png = blob();
    const share = vi.fn().mockRejectedValue(new Error('share unavailable'));
    const download = vi.fn();

    const outcome = await shareSavingsCard(model, {
      renderBlob: () => Promise.resolve(png),
      canShare: () => true,
      share,
      download,
    });

    expect(outcome).toBe('downloaded');
    expect(download).toHaveBeenCalledWith(png, 'mfg-savings-en.png');
  });

  it('returns error when PNG rendering yields null', async () => {
    const download = vi.fn();

    const outcome = await shareSavingsCard(makeModel(), { renderBlob: () => Promise.resolve(null), download });

    expect(outcome).toBe('error');
    expect(download).not.toHaveBeenCalled();
  });

  it('returns error when PNG rendering throws', async () => {
    const download = vi.fn();

    const outcome = await shareSavingsCard(makeModel(), {
      renderBlob: () => Promise.reject(new Error('canvas unavailable')),
      download,
    });

    expect(outcome).toBe('error');
    expect(download).not.toHaveBeenCalled();
  });

  it('returns error when download throws', async () => {
    const outcome = await shareSavingsCard(makeModel(), {
      renderBlob: () => Promise.resolve(blob()),
      download() {
        throw new Error('download blocked');
      },
    });

    expect(outcome).toBe('error');
  });
});

describe('mfgPlan share copy', () => {
  const expectedEn = {
    button: 'Share my savings',
    preparing: 'Preparing card…',
    headline: 'I saved {{amount}} with MFG',
    subline: 'Tracked in my MFG savings ledger',
    brand: 'MFG',
    shared: 'Share card opened.',
    downloaded: 'Share card downloaded.',
    error: "Couldn't create the share card. Try again.",
  };

  const expectedAr = {
    button: 'شارك مدخراتي',
    preparing: 'جارٍ إعداد البطاقة…',
    headline: 'وفّرت {{amount}} مع MFG',
    subline: 'مُسجّلة في سجل مدخراتي مع MFG',
    brand: 'MFG',
    shared: 'تم فتح بطاقة المشاركة.',
    downloaded: 'تم تنزيل بطاقة المشاركة.',
    error: 'تعذّر إنشاء بطاقة المشاركة. حاول مرة أخرى.',
  };

  it('defines the exact share copy in both locale bundles', () => {
    expect(enPlan.mfgPlan.share).toEqual(expectedEn);
    expect(arPlan.mfgPlan.share).toEqual(expectedAr);
  });

  it('keeps identical non-empty share key sets and the amount placeholder', () => {
    expect(Object.keys(arPlan.mfgPlan.share).sort()).toEqual(Object.keys(enPlan.mfgPlan.share).sort());
    for (const key of Object.keys(expectedEn)) {
      expect(enPlan.mfgPlan.share[key as keyof typeof expectedEn].trim()).not.toBe('');
      expect(arPlan.mfgPlan.share[key as keyof typeof expectedAr].trim()).not.toBe('');
    }
    expect(enPlan.mfgPlan.share.headline).toContain('{{amount}}');
    expect(arPlan.mfgPlan.share.headline).toContain('{{amount}}');
  });

  it('builds D13-compliant cards from the shipped copy', () => {
    const enModel = buildShareCardModel({
      totalSaved: 245.5,
      locale: 'en',
      copy: {
        headline: enPlan.mfgPlan.share.headline,
        subline: enPlan.mfgPlan.share.subline,
        brand: enPlan.mfgPlan.share.brand,
      },
    });
    const arModel = buildShareCardModel({
      totalSaved: 245.5,
      locale: 'ar-ly',
      copy: {
        headline: arPlan.mfgPlan.share.headline,
        subline: arPlan.mfgPlan.share.subline,
        brand: arPlan.mfgPlan.share.brand,
      },
    });

    expect(enModel.headline).toBe(`I saved ${formatAmount(245.5, 'en')} with MFG`);
    expect(enModel.subline).toBe('Tracked in my MFG savings ledger');
    expect(arModel.headline).toBe(`وفّرت ${formatAmount(245.5, 'ar-ly')} مع MFG`);
    expect(arModel.subline).toBe('مُسجّلة في سجل مدخراتي مع MFG');
  });
});
