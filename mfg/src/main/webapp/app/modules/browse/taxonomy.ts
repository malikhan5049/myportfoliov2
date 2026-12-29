/**
 * Resolves the i18n key for a taxonomy term. Root DOMAIN terms use the `.label` suffix because the same JSON object
 * also holds their children; leaf DOMAIN terms and every OFFER_TYPE term map to their own code.
 */
export const taxonomyLabelKey = (code: string, dimension: 'DOMAIN' | 'OFFER_TYPE'): string =>
  dimension === 'DOMAIN' && !code.includes('.') ? `mfgApp.OfferTaxonomy.${code}.label` : `mfgApp.OfferTaxonomy.${code}`;
