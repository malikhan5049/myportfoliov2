import React, { lazy, type ComponentType } from 'react';
import { translate } from 'react-jhipster';

import type { OfferMapProps } from './OfferMap';

export const OfferMapUnavailable = () => (
  <div className="offer-map offer-map--unavailable" data-cy="offer-map">
    <div className="alert alert-warning offer-map__unavailable" role="status" data-cy="offer-map-unavailable">
      {translate('mfgBrowse.map.unavailable') as string}
    </div>
  </div>
);

type OfferMapModule = { default: ComponentType<OfferMapProps> };

export const createLazyOfferMap = (loader: () => Promise<OfferMapModule> = () => import('./OfferMap')) =>
  lazy(() => loader().catch(() => ({ default: OfferMapUnavailable })));

export const LazyOfferMap = createLazyOfferMap();

export default LazyOfferMap;
