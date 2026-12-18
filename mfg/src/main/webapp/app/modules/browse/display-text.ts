export interface DisplayLocalizedResult {
  text: string;
  englishOnlyBadge: boolean;
}

const clean = (value: string | null | undefined): string => (typeof value === 'string' ? value.trim() : '');

/**
 * Picks the localized text of an offer field and flags when the Arabic surface has to
 * fall back to the English source (shown with the `mfgBrowse.englishOnly` badge).
 */
export const displayLocalized = (en: string | null | undefined, ar: string | null | undefined, locale: string): DisplayLocalizedResult => {
  const english = clean(en);
  const arabic = clean(ar);
  const isArabic = (locale ?? '').toLowerCase().startsWith('ar');

  if (isArabic) {
    if (arabic) {
      return { text: arabic, englishOnlyBadge: false };
    }
    return { text: english, englishOnlyBadge: true };
  }

  return { text: english || arabic, englishOnlyBadge: false };
};

export default displayLocalized;
