import React from 'react';
import { translate } from 'react-jhipster';

import type { OfferMatch, TaxonomyTerm } from '../api/types';

export const OSM_ATTRIBUTION_URL = 'https://www.openstreetmap.org/copyright';

export interface MatchReasonProps {
  match?: OfferMatch | null;
  locale: string;
  terms?: TaxonomyTerm[];
}

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

const localizedAnchorName = (match: OfferMatch, locale: string): string => {
  const anchor = match.anchor;
  if (!anchor) {
    return '';
  }
  const en = clean(anchor.nameEn);
  const ar = clean(anchor.nameAr);
  return locale === 'ar-ly' ? ar || en : en || ar;
};

const formatMatchDistance = (metres: number): string => {
  const distance =
    metres < 1000
      ? (translate('mfgBrowse.offer.distanceMetres', { distance: Math.round(metres) }) as string)
      : (translate('mfgBrowse.offer.distanceKm', { distance: Math.round((metres / 1000) * 10) / 10 }) as string);
  return translate('mfgBrowse.match.distance', { distance }) as string;
};

const reasonText = (match: OfferMatch, locale: string): string => {
  const name = localizedAnchorName(match, locale);
  switch (match.method) {
    case 'BRAND':
      return name ? (translate('mfgBrowse.match.nearbyBrand', { name }) as string) : (translate('mfgBrowse.match.nearbyProduct') as string);
    case 'BRANCH':
      return name ? (translate('mfgBrowse.match.nearbyPlace', { name }) as string) : (translate('mfgBrowse.match.nearbyProduct') as string);
    case 'CITY':
      return name
        ? (translate('mfgBrowse.match.cityOffer', { city: name }) as string)
        : (translate('mfgBrowse.match.nearbyProduct') as string);
    case 'PRODUCT_EXACT':
    case 'WEBSITE':
    case 'PRODUCT_CATEGORY':
      return translate('mfgBrowse.match.nearbyProduct') as string;
    case 'KEYWORD':
      return translate('mfgBrowse.match.keyword') as string;
    default:
      return '';
  }
};

export const MatchReason = ({ match, locale }: MatchReasonProps) => {
  if (!match || match.method === 'NONE') {
    return null;
  }

  const text = reasonText(match, locale);
  const hasDistance = typeof match.distanceMetres === 'number' && Number.isFinite(match.distanceMetres) && match.distanceMetres >= 0;
  const showLowerConfidence = match.method === 'PRODUCT_CATEGORY' || (typeof match.confidence === 'number' && match.confidence <= 0.6);
  const showOsmAttribution = match.anchor?.source === 'OSM';

  if (!text && !hasDistance && !showOsmAttribution) {
    return null;
  }

  return (
    <div className="browse-match-reason small text-body-secondary d-flex flex-wrap align-items-center gap-2" data-testid="match-reason">
      {text ? <span data-testid="match-reason-text">{text}</span> : null}
      {hasDistance ? (
        <span className="badge text-bg-light" data-testid="match-distance">
          {formatMatchDistance(match.distanceMetres as number)}
        </span>
      ) : null}
      {showLowerConfidence ? (
        <span className="badge text-bg-warning" data-testid="match-lower-confidence">
          {translate('mfgBrowse.match.lowerConfidence') as string}
        </span>
      ) : null}
      {showOsmAttribution ? (
        <a
          href={OSM_ATTRIBUTION_URL}
          target="_blank"
          rel="noopener noreferrer"
          data-testid="osm-attribution"
          onClick={event => event.stopPropagation()}
          onKeyDown={event => event.stopPropagation()}
        >
          {translate('mfgBrowse.attribution.osm') as string}
        </a>
      ) : null}
    </div>
  );
};

export default MatchReason;
