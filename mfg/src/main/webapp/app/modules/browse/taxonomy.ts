import { translate } from 'react-jhipster';

import type { TaxonomyDimension } from './api/types';

/**
 * Resolves the i18n key for a taxonomy term. Root DOMAIN terms use the `.label` suffix because the same JSON object
 * also holds their children; leaf DOMAIN terms and every OFFER_TYPE term map to their own code.
 */
export const taxonomyLabelKey = (code: string, dimension: 'DOMAIN' | 'OFFER_TYPE'): string =>
  dimension === 'DOMAIN' && !code.includes('.') ? `mfgApp.OfferTaxonomy.${code}.label` : `mfgApp.OfferTaxonomy.${code}`;

export interface TaxonomyLabelSource {
  code: string;
  dimension: TaxonomyDimension;
  labelEn?: string | null;
  labelAr?: string | null;
}

const isResolvedTranslation = (value: unknown, key: string): value is string =>
  typeof value === 'string' && value.length > 0 && value !== key && !value.includes(`[${key}]`);

/**
 * Resolves a localized taxonomy label. Uses the registered `mfgApp.OfferTaxonomy.*` translation first and falls back to
 * the term's API labels (or the raw code) when the i18n bundle is not registered yet.
 */
export const resolveTaxonomyLabel = (source: TaxonomyLabelSource, locale: string): string => {
  const key = taxonomyLabelKey(source.code, source.dimension);
  const fallback = (locale === 'ar-ly' ? source.labelAr || source.labelEn : source.labelEn || source.labelAr)?.trim() || source.code;
  const translated = translate(key, { defaultValue: fallback }) as unknown;
  return isResolvedTranslation(translated, key) ? translated : fallback;
};
