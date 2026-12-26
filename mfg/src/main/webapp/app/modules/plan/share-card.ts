import { formatAmount } from './plan-format';

export type ShareCardCopy = {
  headline: string;
  subline: string;
  brand: string;
};

export type ShareCardModel = {
  locale: string;
  dir: 'ltr' | 'rtl';
  brand: string;
  headline: string;
  subline: string;
  amount: string;
  width: 1080;
  height: 1080;
};

export type ShareCardOutcome = 'shared' | 'downloaded' | 'cancelled' | 'error';

export type ShareCardShareData = ShareData & { files: File[] };

export type ShareCardDeps = {
  renderBlob?: (model: ShareCardModel) => Promise<Blob | null>;
  download?: (blob: Blob, filename: string) => void;
  share?: (data: ShareCardShareData) => Promise<void>;
  canShare?: (data: ShareCardShareData) => boolean;
};

const CARD_SIZE = 1080;
const SVG_NS = 'http://www.w3.org/2000/svg';
const FONT_FAMILY =
  "system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, 'Noto Sans Arabic', 'Segoe UI Arabic', Tahoma, sans-serif";

const XML_ESCAPE_MAP: Record<string, string> = {
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;',
};

const escapeXml = (value: string): string => value.replace(/[&<>"']/g, character => XML_ESCAPE_MAP[character] ?? character);

export const buildShareCardModel = ({
  totalSaved,
  locale,
  copy,
}: {
  totalSaved: number;
  locale: string;
  copy: ShareCardCopy;
}): ShareCardModel => {
  const effectiveLocale = locale || 'en';
  const safeTotal = Number.isFinite(totalSaved) ? totalSaved : 0;
  const amount = formatAmount(safeTotal, effectiveLocale);

  return {
    locale: effectiveLocale,
    dir: effectiveLocale === 'ar-ly' ? 'rtl' : 'ltr',
    brand: copy.brand,
    headline: copy.headline.replace('{{amount}}', amount),
    subline: copy.subline,
    amount,
    width: CARD_SIZE,
    height: CARD_SIZE,
  };
};

export const buildShareCardSvg = (model: ShareCardModel): string => {
  const parentDirection = model.dir === 'rtl' ? 'rtl' : 'ltr';
  const brand = escapeXml(model.brand);
  const headline = escapeXml(model.headline);
  const subline = escapeXml(model.subline);
  const amount = escapeXml(model.amount);

  return [
    `<svg xmlns="${SVG_NS}" width="${model.width}" height="${model.height}" viewBox="0 0 ${model.width} ${model.height}" direction="${parentDirection}" role="img" aria-label="${headline}" font-family="${FONT_FAMILY}">`,
    '  <defs>',
    '    <linearGradient id="mfgShareBackground" x1="0" y1="0" x2="1" y2="1">',
    '      <stop offset="0%" stop-color="#1f1147" />',
    '      <stop offset="55%" stop-color="#4c1d95" />',
    '      <stop offset="100%" stop-color="#be185d" />',
    '    </linearGradient>',
    '  </defs>',
    `  <rect width="${model.width}" height="${model.height}" fill="url(#mfgShareBackground)" />`,
    '  <circle cx="900" cy="180" r="220" fill="#ffffff" fill-opacity="0.08" />',
    '  <circle cx="160" cy="900" r="280" fill="#ffffff" fill-opacity="0.06" />',
    '  <circle cx="820" cy="940" r="120" fill="#ffffff" fill-opacity="0.05" />',
    `  <text x="540" y="200" text-anchor="middle" direction="${parentDirection}" fill="#ede9fe" font-size="46" font-weight="600" letter-spacing="10">${brand}</text>`,
    `  <text x="540" y="540" text-anchor="middle" direction="${parentDirection}" fill="#ffffff" font-size="128" font-weight="800" style="font-variant-numeric: tabular-nums">${amount}</text>`,
    `  <text x="540" y="720" text-anchor="middle" direction="${parentDirection}" fill="#ffffff" font-size="56" font-weight="600">${headline}</text>`,
    `  <text x="540" y="812" text-anchor="middle" direction="${parentDirection}" fill="#e9d5ff" font-size="34" font-weight="400">${subline}</text>`,
    '</svg>',
  ].join('\n');
};

export const shareCardFileName = (locale: string): string => `mfg-savings-${locale || 'en'}.png`;

export const renderShareCardPng = (model: ShareCardModel): Promise<Blob | null> => {
  if (
    typeof Image === 'undefined' ||
    typeof document === 'undefined' ||
    typeof URL === 'undefined' ||
    typeof URL.createObjectURL !== 'function'
  ) {
    return Promise.resolve(null);
  }

  return new Promise<Blob | null>(resolve => {
    let objectUrl: string | null = null;
    let settled = false;

    const finish = (blob: Blob | null) => {
      if (settled) return;
      settled = true;
      if (objectUrl) {
        try {
          URL.revokeObjectURL(objectUrl);
        } catch {
          // Ignore revoke failures: the render outcome is already determined.
        }
        objectUrl = null;
      }
      resolve(blob);
    };

    try {
      const svgBlob = new Blob([buildShareCardSvg(model)], { type: 'image/svg+xml;charset=utf-8' });
      objectUrl = URL.createObjectURL(svgBlob);
      const image = new Image();
      image.onload = () => {
        try {
          const canvas = document.createElement('canvas');
          canvas.width = CARD_SIZE;
          canvas.height = CARD_SIZE;
          const context = typeof canvas.getContext === 'function' ? canvas.getContext('2d') : null;
          if (!context || typeof canvas.toBlob !== 'function') {
            finish(null);
            return;
          }
          context.drawImage(image, 0, 0, CARD_SIZE, CARD_SIZE);
          canvas.toBlob(blob => finish(blob ?? null), 'image/png');
        } catch {
          finish(null);
        }
      };
      image.onerror = () => finish(null);
      image.src = objectUrl;
    } catch {
      finish(null);
    }
  });
};

const defaultDownload = (blob: Blob, filename: string): void => {
  if (typeof document === 'undefined' || typeof URL === 'undefined' || typeof URL.createObjectURL !== 'function') {
    throw new Error('Download is unavailable');
  }
  const url = URL.createObjectURL(blob);
  try {
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.rel = 'noopener';
    link.style.display = 'none';
    const parent = document.body ?? document.documentElement;
    parent?.appendChild(link);
    link.click();
    link.remove();
  } finally {
    try {
      URL.revokeObjectURL(url);
    } catch {
      // Ignore revoke failures: the download was already initiated.
    }
  }
};

const isAbortError = (error: unknown): boolean =>
  typeof error === 'object' && error !== null && (error as { name?: unknown }).name === 'AbortError';

export const shareSavingsCard = async (model: ShareCardModel, deps: ShareCardDeps = {}): Promise<ShareCardOutcome> => {
  try {
    const renderBlob = deps.renderBlob ?? renderShareCardPng;
    const blob = await renderBlob(model);
    if (!blob) {
      return 'error';
    }

    const filename = shareCardFileName(model.locale);
    const file = new File([blob], filename, { type: 'image/png' });
    const shareData: ShareCardShareData = { files: [file], title: model.headline };

    const shareFn =
      deps.share ??
      (typeof navigator !== 'undefined' && typeof navigator.share === 'function'
        ? (data: ShareCardShareData) => navigator.share(data)
        : undefined);
    const canShareFn =
      deps.canShare ??
      (typeof navigator !== 'undefined' && typeof navigator.canShare === 'function'
        ? (data: ShareCardShareData) => navigator.canShare(data)
        : undefined);

    let shareable = false;
    if (shareFn && canShareFn) {
      try {
        shareable = Boolean(canShareFn(shareData));
      } catch {
        shareable = false;
      }
    }

    if (shareable && shareFn) {
      try {
        await shareFn(shareData);
        return 'shared';
      } catch (error) {
        if (isAbortError(error)) {
          return 'cancelled';
        }
        // Any other share failure falls back to downloading the card.
      }
    }

    const download = deps.download ?? defaultDownload;
    download(blob, filename);
    return 'downloaded';
  } catch {
    return 'error';
  }
};
